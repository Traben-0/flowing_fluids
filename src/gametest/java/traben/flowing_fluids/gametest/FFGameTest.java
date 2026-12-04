package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.config.FFConfig;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Objects;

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
public abstract class FFGameTest implements CustomTestMethodInvoker {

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

    @Override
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
    }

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
        return helper.assertionException(Component.literal(message));
    }

    //endregion
}
