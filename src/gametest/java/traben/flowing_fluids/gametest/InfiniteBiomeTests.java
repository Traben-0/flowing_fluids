package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.config.FFConfig;

/**
 * Water in infinite biomes (oceans, rivers, beaches and swamps) at and below sea level, which refills rather than running
 * out, see FFFluidUtils#matchInfiniteBiomes and MixinWaterFluid#ff$tryBiomeFillOrDrain.
 * <p>
 * Infinite biome behaviour only applies above y=0, and test structures are placed near the bottom of the world, so these
 * build on a {@link Site#raised} site at {@link #ORIGIN_Y}, with the sea level set {@link #SEA_Y} blocks above its floor.
 * The biome of each site is set as /fillbiome does. The infinite biome chances are all 1, so the outcome is certain,
 * and random ticks are called directly to check their result straight away.
 * <p>
 * Infinite biome behaviour also needs sky light, which the light engine works out on its own thread some time after a
 * site is built, so each test builds its site, then waits in a {@link #whenLit} sequence until the sky light it relies on
 * is there before adding water.
 */
public class InfiniteBiomeTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:infinite_biomes";

    /** Absolute height of each test's site. */
    static final int ORIGIN_Y = 100;
    /** Sea level, relative to the site. */
    static final int SEA_Y = 3;

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        configureInfiniteBiomes(config);
    }

    /** The config of every infinite biome test, also used by {@link OutsideInfiniteBiomeTests}. */
    static void configureInfiniteBiomes(FFConfig config) {
        config.defaultSeaLevelOverride = ORIGIN_Y + SEA_Y;
        config.oceanRiverSwampRefillChance = 1;
        config.infiniteWaterBiomeNonConsumeChance = 1;
        config.infiniteWaterBiomeDrainSurfaceChance = 1;
    }

    static Site site(GameTestHelper helper, ResourceKey<Biome> biome) {
        Site site = Site.raised(helper, ORIGIN_Y);
        site.setBiome(biome);
        return site;
    }

    /**
     * @return a sequence that first waits until the position sees the sky, or doesn't, then continues.
     * Later steps go on the returned sequence, the game test ticker can't take new scheduled actions from within one.
     */
    static GameTestSequence whenLit(Site site, int x, int y, int z, boolean skyLight) {
        return site.helper().startSequence().thenWaitUntil(() -> {
            int light = site.level().getBrightness(LightLayer.SKY, site.abs(x, y, z));
            assertTrue(site.helper(), skyLight == light > 0, "waiting for the light engine, sky light at "
                    + x + "," + y + "," + z + " should be " + (skyLight ? "above 0" : "0") + " but is " + light);
        });
    }

    static void randomTick(Site site, int x, int y, int z) {
        site.fluidAt(x, y, z).randomTick(site.level(), site.abs(x, y, z), site.level().getRandom());
    }

    /** @return what the infinite biome checks see at a position, for failure messages */
    static String describe(Site site, int x, int y, int z) {
        BlockPos pos = site.abs(x, y, z);
        var biome = site.level().getBiome(pos);
        return "[at " + x + "," + y + "," + z + ": biome " + biome.unwrapKey().map(k -> k.location().toString()).orElse("?")
                + (FFFluidUtils.matchInfiniteBiomes(biome) ? " (infinite)" : "")
                + ", sky light " + site.level().getBrightness(LightLayer.SKY, pos)
                + ", y " + pos.getY() + ", sea level " + FFFluidUtils.seaLevel(site.level())
                + ", water below " + site.amountAt(x, y - 1, z, Fluids.WATER) + "]";
    }

    //region flowing

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void flowingBelowSeaLevelDoesNotConsumeWater(GameTestHelper helper) {
        Site site = site(helper, Biomes.OCEAN);
        site.basin(3, 3, 2);

        whenLit(site, 2, 1, 2, true)
                .thenExecute(() -> site.setFluid(2, 1, 2, Fluids.WATER, 8))
                .thenIdle(60)
                .thenExecute(() -> assertTrue(helper, site.totalFluid(Fluids.WATER) > 8,
                        "water should have spread without being used up, total is " + site.totalFluid(Fluids.WATER)
                                + " " + describe(site, 2, 1, 2)))
                .thenSucceed();
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void surfaceWaterAtSeaLevelDrainsIntoTheSea(GameTestHelper helper) {
        Site site = site(helper, Biomes.OCEAN);
        seaLevelColumnWalls(site);

        whenLit(site, 1, SEA_Y, 1, true)
                .thenExecute(() -> seaLevelColumnWater(site))
                .thenWaitUntil(() -> {
                    assertEquals(helper, 0, site.amountAt(1, SEA_Y, 1, Fluids.WATER), "water left at sea level " + describe(site, 1, SEA_Y, 1));
                    assertEquals(helper, 8, site.amountAt(1, SEA_Y - 1, 1, Fluids.WATER), "sea water below");
                })
                .thenSucceed();
    }

    //endregion

    //region random ticks

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void randomTickRefillsBelowSeaLevel(GameTestHelper helper) {
        Site site = site(helper, Biomes.OCEAN);
        site.basin(1, 1, 2);

        whenLit(site, 1, 1, 1, true).thenExecute(() -> {
            site.setFluid(1, 1, 1, Fluids.WATER, 4);
            randomTick(site, 1, 1, 1);
            assertEquals(helper, 6, site.amountAt(1, 1, 1, Fluids.WATER), "water after a random tick " + describe(site, 1, 1, 1));
        }).thenSucceed();
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void randomTickDoesNotRefillAboveSeaLevel(GameTestHelper helper) {
        Site site = site(helper, Biomes.OCEAN);
        // a 1x1 pool one above sea level
        site.fill(0, SEA_Y, 0, 2, SEA_Y + 2, 2, Blocks.STONE.defaultBlockState());
        site.fill(1, SEA_Y + 1, 1, 1, SEA_Y + 2, 1, Blocks.AIR.defaultBlockState());

        whenLit(site, 1, SEA_Y + 1, 1, true).thenExecute(() -> {
            site.setFluid(1, SEA_Y + 1, 1, Fluids.WATER, 4);
            randomTick(site, 1, SEA_Y + 1, 1);
            assertEquals(helper, 4, site.amountAt(1, SEA_Y + 1, 1, Fluids.WATER), "water after a random tick " + describe(site, 1, SEA_Y + 1, 1));
        }).thenSucceed();
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void randomTickRefillNeedsSkyAccess(GameTestHelper helper) {
        Site site = site(helper, Biomes.OCEAN);
        site.basin(1, 1, 3);
        site.setBlock(1, 2, 1, Blocks.STONE.defaultBlockState()); // roof

        whenLit(site, 1, 1, 1, false).thenExecute(() -> {
            site.setFluid(1, 1, 1, Fluids.WATER, 4);
            randomTick(site, 1, 1, 1);
            assertEquals(helper, 4, site.amountAt(1, 1, 1, Fluids.WATER), "water after a random tick " + describe(site, 1, 1, 1));
        }).thenSucceed();
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void randomTickDrainsSurfaceWaterAtSeaLevel(GameTestHelper helper) {
        Site site = site(helper, Biomes.OCEAN);
        seaLevelColumnWalls(site);

        whenLit(site, 1, SEA_Y, 1, true).thenExecute(() -> {
            seaLevelColumnWater(site);
            randomTick(site, 1, SEA_Y, 1);
            assertEquals(helper, 2, site.amountAt(1, SEA_Y, 1, Fluids.WATER), "water at sea level after a random tick " + describe(site, 1, SEA_Y, 1));
            assertEquals(helper, 8, site.amountAt(1, SEA_Y - 1, 1, Fluids.WATER), "sea water below");
        }).thenSucceed();
    }

    //endregion

    /** The walls of a 1x1 column, open to the sky, its floor just below sea level. */
    private static void seaLevelColumnWalls(Site site) {
        site.fill(0, 0, 0, 2, SEA_Y + 1, 2, Blocks.STONE.defaultBlockState());
        site.fill(1, SEA_Y - 1, 1, 1, SEA_Y + 1, 1, Blocks.AIR.defaultBlockState());
    }

    /** The water of the column: full sea water just below sea level, with 4 water on top of it at sea level. */
    private static void seaLevelColumnWater(Site site) {
        site.setFluid(1, SEA_Y - 1, 1, Fluids.WATER, 8);
        site.setFluid(1, SEA_Y, 1, Fluids.WATER, 4);
    }
}
