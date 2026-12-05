package traben.flowing_fluids.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import traben.flowing_fluids.FFFluidUtils;

import java.util.function.IntPredicate;

/**
 * An 8x8x8 area to build a test in, at a given origin. Positions are relative to the origin, 0..7 on each axis.
 * <p>
 * {@link #of} is the test structure itself. {@link #raised} is the area straight above it at another height, for
 * behaviour that depends on the absolute height, as the test structures are always placed near the bottom of the world.
 * Test structures are spaced far enough apart that raised sites, and biomes set on them, never overlap other tests.
 */
public record Site(GameTestHelper helper, BlockPos origin) {

    public static Site of(GameTestHelper helper) {
        return new Site(helper, helper.absolutePos(BlockPos.ZERO));
    }

    /**
     * @return the site straight above the test structure, with its origin at the given absolute y.
     * Test structures are 5 or more blocks apart, so sites never overlap, but see {@link #setBiome}.
     */
    public static Site raised(GameTestHelper helper, int absoluteY) {
        BlockPos structure = helper.absolutePos(BlockPos.ZERO);
        return new Site(helper, new BlockPos(structure.getX(), absoluteY, structure.getZ()));
    }

    public ServerLevel level() {
        return helper.getLevel();
    }

    public BlockPos abs(int x, int y, int z) {
        return origin.offset(x, y, z);
    }

    //region building

    public void setBlock(int x, int y, int z, BlockState state) {
        level().setBlock(abs(x, y, z), state, 3);
    }

    /** Fills the given relative box, inclusive, with a block state. */
    public void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    setBlock(x, y, z, state);
                }
            }
        }
    }

    /**
     * Builds an open topped stone basin with its floor at y=0 and walls up to {@code wallHeight}.
     * The inside spans x and z 1..sizeX and 1..sizeZ, from y=1.
     */
    public void basin(int sizeX, int sizeZ, int wallHeight) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        fill(0, 0, 0, sizeX + 1, 0, sizeZ + 1, stone);
        fill(0, 1, 0, sizeX + 1, wallHeight, 0, stone);
        fill(0, 1, sizeZ + 1, sizeX + 1, wallHeight, sizeZ + 1, stone);
        fill(0, 1, 0, 0, wallHeight, sizeZ + 1, stone);
        fill(sizeX + 1, 1, 0, sizeX + 1, wallHeight, sizeZ + 1, stone);
    }

    /** Places {@code amount} (1-8) of the fluid at the relative position. */
    public void setFluid(int x, int y, int z, Fluid fluid, int amount) {
        setBlock(x, y, z, FFFluidUtils.getBlockForFluidByAmount(fluid, amount));
    }

    /** Fills the given relative box, inclusive, with {@code amount} of the fluid per block. */
    public void fillFluid(int x0, int y0, int z0, int x1, int y1, int z1, Fluid fluid, int amount) {
        fill(x0, y0, z0, x1, y1, z1, FFFluidUtils.getBlockForFluidByAmount(fluid, amount));
    }

    /** Margin around the site that {@link #setBiome} also fills. */
    public static final int BIOME_MARGIN = 4;

    /**
     * Sets the biome of the site, as /fillbiome does, so that {@code level.getBiome()} reads it everywhere in the site.
     * <p>
     * Biomes are stored per 4x4x4 blocks, and getBiome() blends them, reading either a position's own cell or the
     * neighbouring one on each axis, so positions near the edge of a filled area can read the biome just outside it.
     * This fills a {@link #BIOME_MARGIN} around the site too, which reaches into the space of neighbouring tests, so
     * every test of a batch that sets a biome must set the same one.
     */
    public void setBiome(ResourceKey<Biome> biome) {
        int far = FFGameTest.SIZE - 1 + BIOME_MARGIN;
        BlockPos from = abs(-BIOME_MARGIN, -BIOME_MARGIN, -BIOME_MARGIN);
        BlockPos to = abs(far, far, far);
        //#if MC >= 12100
        FillBiomeCommand.fill(level(), from, to, biome(level(), biome))
                .ifRight(e -> {
                    throw FFGameTest.failure(helper, "could not set the biome: " + e.getMessage());
                });
        //#else
        //$$ // fill() is private before 1.21, so this runs the command itself
        //$$ String command = "fillbiome %d %d %d %d %d %d %s".formatted(from.getX(), from.getY(), from.getZ(),
        //$$         to.getX(), to.getY(), to.getZ(), biome.location());
        //$$ try {
        //$$     level().getServer().getCommands().getDispatcher().execute(command,
        //$$             level().getServer().createCommandSourceStack().withLevel(level()).withSuppressedOutput());
        //$$ } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
        //$$     throw FFGameTest.failure(helper, "could not set the biome: " + e.getMessage());
        //$$ }
        //#endif
    }

    /** @return the biome registered under the key */
    public static Holder.Reference<Biome> biome(ServerLevel level, ResourceKey<Biome> biome) {
        //#if MC >= 12102
        return level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
        //#else
        //$$ return level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(biome);
        //#endif
    }

    //endregion

    //region reading

    public FluidState fluidAt(int x, int y, int z) {
        return level().getFluidState(abs(x, y, z));
    }

    /** Real time each failed {@link #assertSkyLight} check waits, so a test waiting 100 ticks gives the light engine 10 seconds. */
    public static final long LIGHT_WAIT_MILLIS = 100;

    /**
     * For a wait step: fails unless the sky light at the relative position is as expected, after first pausing the server
     * thread for {@link #LIGHT_WAIT_MILLIS}, so the next check comes some real time later.
     * <p>
     * The light engine runs on its own thread, shared by the whole world, and can be busy for seconds with the sky light
     * of other areas, so blocks just placed can keep their old light for that long. The test server runs ticks as fast
     * as it can, so without the pause that can be thousands of ticks, longer than any test waits. Blocking until the
     * light engine is done instead deadlocks, as it needs the server thread to finish.
     */
    public void assertSkyLight(int x, int y, int z, IntPredicate expected, String expectation) {
        int light = level().getBrightness(LightLayer.SKY, abs(x, y, z));
        if (expected.test(light)) return;
        try {
            Thread.sleep(LIGHT_WAIT_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        throw FFGameTest.failure(helper, "waiting for the light engine, sky light at " + x + "," + y + "," + z
                + " should be " + expectation + " but is " + light);
    }

    /** @return the amount of the fluid at the relative position, 0 if it holds none or a different fluid */
    public int amountAt(int x, int y, int z, Fluid fluid) {
        FluidState state = fluidAt(x, y, z);
        return FFFluidUtils.isSame(state.getType(), fluid) ? state.getAmount() : 0;
    }

    /** @return the total amount of the fluid in the relative box, inclusive */
    public int totalFluid(int x0, int y0, int z0, int x1, int y1, int z1, Fluid fluid) {
        int total = 0;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    total += amountAt(x, y, z, fluid);
                }
            }
        }
        return total;
    }

    /** @return the total amount of the fluid within the whole site */
    public int totalFluid(Fluid fluid) {
        int last = FFGameTest.SIZE - 1;
        return totalFluid(0, 0, 0, last, last, last, fluid);
    }

    /** @return how many blocks within the whole site hold some of the fluid */
    public int blocksHolding(Fluid fluid) {
        int count = 0;
        for (int x = 0; x < FFGameTest.SIZE; x++) {
            for (int y = 0; y < FFGameTest.SIZE; y++) {
                for (int z = 0; z < FFGameTest.SIZE; z++) {
                    if (amountAt(x, y, z, fluid) > 0) count++;
                }
            }
        }
        return count;
    }

    /** Fails the test on the first tick the total amount of the fluid in the site differs from {@code expected}. */
    public void assertConservedEveryTick(Fluid fluid, int expected) {
        helper.onEachTick(() -> FFGameTest.assertEquals(helper, expected, totalFluid(fluid),
                "total " + FFGameTest.name(fluid) + " at tick " + helper.getTick()));
    }

    //endregion
}
