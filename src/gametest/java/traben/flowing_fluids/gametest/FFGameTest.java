package traben.flowing_fluids.gametest;

//#if FABRIC && MC >= 12105
import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
//#endif
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import traben.flowing_fluids.FFBucketItem;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.config.FFConfig;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Base for the game test classes, each listed as a {@code fabric-gametest} entrypoint in the test mod's fabric.mod.json.
 * <p>
 * Tests run inside the default empty 8x8x8 test structure, positions are relative to it, so 0..7 on each axis.
 * They build their own stone basins with {@link #basin}, as the area around the structure is not guaranteed to hold fluid.
 * See {@link Site} to build somewhere else, e.g. at a height the test structure can't be placed at.
 * <p>
 * Every test runs with {@link #useTestConfig()} applied, which turns off the random gains and losses of fluid
 * (evaporation, rain and biome refilling, draining) so that tests can assert the exact amount of fluid in their basin.
 * <p>
 * The config is shared by every test on the server, and the tests of a batch run at the same time, so a class that needs
 * other settings overrides {@link #configure} and runs all its tests in its own {@link #environment()}: each environment
 * runs as a separate batch, one after another. Environments are defined in data/flowing_fluids_gametest/test_environment.
 */
public abstract class FFGameTest
        //#if FABRIC && MC >= 12105
        implements CustomTestMethodInvoker
        //#endif
{

    public static final String DEFAULT_ENVIRONMENT = "minecraft:default";

    /** Structure size of the default test structure, fabric-gametest-api-v1:empty. */
    public static final int SIZE = 8;
    /** @return the test environment every test in this class must declare, see {@link #configure} */
    protected String environment() {
        return DEFAULT_ENVIRONMENT;
    }

    /** Changes the config from {@link #useTestConfig()} for every test in this class. */
    protected void configure(FFConfig config) {
    }

    //#if FABRIC && MC >= 12105
    @Override
    //#endif
    public void invokeTestMethod(GameTestHelper helper, Method method) throws ReflectiveOperationException {
        String declared = method.getAnnotation(GameTest.class).environment();
        if (!declared.equals(environment())) {
            // it would run in a batch with tests expecting other settings
            throw failure(helper, method.getName() + " must declare environment = \"" + environment() + "\", like the rest of its class");
        }

        useTestConfig();
        configure(FlowingFluids.config);
        try {
            method.invoke(this, helper);
        } catch (InvocationTargetException e) {
            // keep game test assertion failures unwrapped so they report properly
            if (e.getTargetException() instanceof RuntimeException runtime) throw runtime;
            throw e;
        }
    }

    /**
     * Applies the config every test expects, before {@link #configure}. Everything a test class changes in
     * {@link #configure} must be reset here, so the next batch starts from the same settings.
     */
    public static void useTestConfig() {
        FFConfig config = FlowingFluids.config;
        config.enableMod = true;
        config.enableDisplacement = true;
        config.enablePistonPushing = true;
        config.easyPistonPump = true;
        config.fluidBlacklist.clear();
        config.flowToEdges = true;
        config.waterLogFlowModeV2 = FFConfig.WaterLogFlowMode.IN_AND_OUT;
        config.waterFlowDistance = 4;
        config.lavaFlowDistance = 2;
        config.lavaNetherFlowDistance = 4;

        // vanilla sea level, which is below the test structures
        config.defaultSeaLevelOverride = Integer.MIN_VALUE;
        config.dimensionSeaLevelOverrides.clear();
        config.fastBiomeRefillAtSeaLevelOnly = false;

        // no random fluid gains or losses
        config.rainRefillChance = 0;
        config.oceanRiverSwampRefillChance = 0;
        config.evaporationChanceV2 = 0;
        config.evaporationNetherChance = 0;
        config.farmlandDrainWaterChance = 0;
        config.concreteDrainsWaterChance = 0;
        config.drinkWaterToBreedAnimalChance = 0;
        config.infiniteWaterBiomeNonConsumeChance = 0;
        config.infiniteWaterBiomeDrainSurfaceChance = 0;

        // auto performance would stop fluids flowing away from players, and the test server has none
        config.autoPerformanceMode = FFConfig.AutoPerformance.OFF;
        config.playerBlockDistanceForFlowing = 0;
        config.tickDelaySpread = 0;

        config.flowSoundChance = 0;

        // defaults, some tests change these briefly
        config.minWaterLevelForIce = 4;
        config.minLavaLevelForObsidian = 6;
        config.displacementDepthMultiplier = 1;

        config.create_infinitePipes = false;
        config.tfc_enableCompat = true;
    }

    //region players and items

    /**
     * Runs an action as a survival player whose eyes are at the centre of the relative block, looking straight down.
     * The player joins the server for the action only, as some item uses need a real server player.
     */
    public static void asPlayerLookingDown(GameTestHelper helper, int x, int y, int z, Consumer<ServerPlayer> action) {
        ServerPlayer player = mockPlayer(helper);
        try {
            player.setGameMode(GameType.SURVIVAL);
            BlockPos eyes = abs(helper, x, y, z);
            player.snapTo(eyes.getX() + 0.5, eyes.getY() + 0.5 - player.getEyeHeight(), eyes.getZ() + 0.5, 0, 90);
            action.accept(player);
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    /** @return a mock player that has joined the server, as GameTestHelper#makeMockServerPlayerInLevel makes */
    private static ServerPlayer mockPlayer(GameTestHelper helper) {
        //#if FORGE && MC < 12002
        //$$ // Forge 1.20.1 sets up the joining player's network channel, which vanilla's mock player has none of, so it
        //$$ // would throw. This is vanilla's mock player, with an embedded channel for its connection
        //$$ ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
        //$$         new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "test-mock-player")) {
        //$$     @Override
        //$$     public boolean isSpectator() {
        //$$         return false;
        //$$     }
        //$$
        //$$     @Override
        //$$     public boolean isCreative() {
        //$$         return true;
        //$$     }
        //$$ };
        //$$ net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        //$$ new io.netty.channel.embedded.EmbeddedChannel(connection);
        //$$ helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player);
        //$$ return player;
        //#elseif NEOFORGE && TFC
        //$$ // TerraFirmaCraft sends its own payload to joining players, which NeoForge refuses to send on a connection that
        //$$ // has none of its channels, as vanilla's mock player's has none. This is vanilla's mock player, with its
        //$$ // connection set up with every channel, as NeoForge's own mock connections are
        //$$ var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
        //$$         new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "test-mock-player"), false);
        //$$ ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
        //$$     @Override
        //$$     public boolean isSpectator() {
        //$$         return false;
        //$$     }
        //$$
        //$$     @Override
        //$$     public boolean isCreative() {
        //$$         return true;
        //$$     }
        //$$ };
        //$$ net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        //$$ new io.netty.channel.embedded.EmbeddedChannel(connection);
        //$$ net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        //$$ helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        //$$ return player;
        //#else
        return helper.makeMockServerPlayerInLevel();
        //#endif
    }

    /** Uses the stack as a player right clicking with it in hand, as ServerPlayerGameMode#useItem does. @return the stack held afterwards */
    public static ItemStack useItem(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        //#if MC >= 12102
        InteractionResult result = stack.use(player.level(), player, InteractionHand.MAIN_HAND);
        if (result instanceof InteractionResult.Success success && success.heldItemTransformedTo() != null) {
            player.setItemInHand(InteractionHand.MAIN_HAND, success.heldItemTransformedTo());
        }
        //#else
        //$$ player.setItemInHand(InteractionHand.MAIN_HAND, stack.use(player.level(), player, InteractionHand.MAIN_HAND).getObject());
        //#endif
        return player.getMainHandItem();
    }

    /** Uses the stack on the top face of the relative block, as a player right clicking that block with it in hand. @return the stack held afterwards */
    public static ItemStack useItemOnTopOf(GameTestHelper helper, ServerPlayer player, ItemStack stack, int x, int y, int z) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos pos = abs(helper, x, y, z);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false)));
        return player.getMainHandItem();
    }

    /** @return a water or lava bucket holding {@code amount} (1-8) */
    public static ItemStack bucketOf(Fluid fluid, int amount) {
        Item item = FFFluidUtils.bucketOf(fluid);
        return ((FFBucketItem) item).ff$bucketOfAmount(new ItemStack(item), amount);
    }

    /** @return the amount of the fluid in a bucket, 0 for an empty bucket, fails for any other item or fluid */
    public static int bucketAmount(GameTestHelper helper, ItemStack stack, Fluid fluid) {
        if (stack.is(Items.BUCKET)) return 0;
        assertTrue(helper, stack.is(FFFluidUtils.bucketOf(fluid)), "expected a bucket of " + name(fluid) + " but was " + stack);
        return 8 - stack.getDamageValue();
    }

    //endregion

    //region version independent lookups

    /** @return the registry id of the fluid, for messages */
    public static String name(Fluid fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid).toString();
    }

    /** @return every entity of the type within the test structure */
    public static <T extends Entity> List<T> entities(GameTestHelper helper, EntityType<T> type) {
        BlockPos from = abs(helper, 0, 0, 0);
        BlockPos to = abs(helper, SIZE, SIZE, SIZE);
        return helper.getLevel().getEntities(type, new AABB(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()), entity -> true);
    }

    //endregion

    //region building and reading, in the test structure, see Site for the same elsewhere

    /**
     * Builds an open topped stone basin with its floor at y=0 and walls up to {@code wallHeight}.
     * The inside spans x and z 1..sizeX and 1..sizeZ, from y=1.
     */
    public static void basin(GameTestHelper helper, int sizeX, int sizeZ, int wallHeight) {
        Site.of(helper).basin(sizeX, sizeZ, wallHeight);
    }

    /** Fills the given relative box, inclusive, with a block state. */
    public static void fill(GameTestHelper helper, int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        Site.of(helper).fill(x0, y0, z0, x1, y1, z1, state);
    }

    /** Places {@code amount} (1-8) of the fluid at the relative position. */
    public static void setFluid(GameTestHelper helper, int x, int y, int z, Fluid fluid, int amount) {
        Site.of(helper).setFluid(x, y, z, fluid, amount);
    }

    /** Fills the given relative box, inclusive, with {@code amount} of the fluid per block. */
    public static void fillFluid(GameTestHelper helper, int x0, int y0, int z0, int x1, int y1, int z1, Fluid fluid, int amount) {
        Site.of(helper).fillFluid(x0, y0, z0, x1, y1, z1, fluid, amount);
    }

    /** @return the absolute position of a relative one, for calling into the mod directly */
    public static BlockPos abs(GameTestHelper helper, int x, int y, int z) {
        return Site.of(helper).abs(x, y, z);
    }

    /** @return the amount of the fluid at the relative position, 0 if it holds none or a different fluid */
    public static int amountAt(GameTestHelper helper, int x, int y, int z, Fluid fluid) {
        return Site.of(helper).amountAt(x, y, z, fluid);
    }

    /** @return the total amount of the fluid within the whole test structure */
    public static int totalFluid(GameTestHelper helper, Fluid fluid) {
        return Site.of(helper).totalFluid(fluid);
    }

    /** @return how many blocks within the whole test structure hold some of the fluid */
    public static int blocksHolding(GameTestHelper helper, Fluid fluid) {
        return Site.of(helper).blocksHolding(fluid);
    }

    /** Fails the test on the first tick the total amount of the fluid in the structure differs from {@code expected}. */
    public static void assertConservedEveryTick(GameTestHelper helper, Fluid fluid, int expected) {
        Site.of(helper).assertConservedEveryTick(fluid, expected);
    }

    /**
     * Whether the chunk runs scheduled block and fluid ticks yet, as ServerLevel#isPositionTickingWithEntitiesLoaded
     * checks: once it is ticking and its entities have loaded, which both happen asynchronously after the test's
     * structure is placed. Until then fluid ticks wait, while block entities, such as a moving piston, already tick, so
     * tests whose timing depends on fluid ticks wait for this before they start.
     */
    public static boolean runsScheduledTicks(GameTestHelper helper, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        //#if MC >= 26.1
        //$$ long chunk = net.minecraft.world.level.ChunkPos.pack(pos);
        //#else
        long chunk = net.minecraft.world.level.ChunkPos.asLong(pos);
        //#endif
        return helper.getLevel().areEntitiesLoaded(chunk) && helper.getLevel().getChunkSource().isPositionTicking(chunk);
    }

    //endregion

    //region assertions

    public static void assertEquals(GameTestHelper helper, Object expected, Object actual, String what) {
        if (!Objects.equals(expected, actual)) {
            throw failure(helper, what + ": expected " + expected + " but was " + actual);
        }
    }

    public static void assertTrue(GameTestHelper helper, boolean condition, String message) {
        if (!condition) throw failure(helper, message);
    }

    public static GameTestAssertException failure(GameTestHelper helper, String message) {
        //#if MC >= 12105
        return helper.assertionException(Component.literal(message));
        //#else
        //$$ return new GameTestAssertException(message);
        //#endif
    }

    //endregion
}
