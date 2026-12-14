package traben.flowing_fluids.gametest;

//#if MC < 12105
//$$ import com.google.gson.JsonObject;
//$$ import com.google.gson.JsonParser;
//$$ import net.fabricmc.fabric.api.gametest.v1.GameTest;
//$$ import net.minecraft.gametest.framework.GameTestGenerator;
//$$ import net.minecraft.gametest.framework.GameTestHelper;
//$$ import net.minecraft.gametest.framework.TestFunction;
//$$
//$$ import java.io.InputStream;
//$$ import java.io.InputStreamReader;
//$$ import java.lang.reflect.InvocationTargetException;
//$$ import java.nio.charset.StandardCharsets;
//$$ import java.util.ArrayList;
//$$ import java.util.Collection;
//$$ import java.util.Collections;
//$$ import java.util.IdentityHashMap;
//$$ import java.util.List;
//$$ import java.util.Set;
//$$ import java.util.function.Consumer;
    //#if FABRIC
    //$$ import net.fabricmc.loader.api.FabricLoader;
    //$$ import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
    //$$ import net.minecraft.gametest.framework.GameTestRegistry;
    //#endif
//#endif
//#if FABRIC
import net.fabricmc.api.DedicatedServerModInitializer;
//#endif

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Runs the game tests on versions before 1.21.5, on Fabric a {@code fabric-gametest} entrypoint like the test classes,
 * on Forge and NeoForge registered by ForgeGameTests and NeoForgeGameTests.
 * <p>
 * Before 1.21.5 Fabric API finds tests by vanilla's own GameTest annotation, which has no test environments, and
 * test environments themselves did not exist yet. The test classes are written for the newer Fabric API, so there they
 * use a copy of its GameTest annotation (see net.fabricmc.fabric.api.gametest.v1.GameTest in this source set), which
 * this turns into vanilla test functions:
 * <ul>
 * <li>each environment is run as a batch, as batches run one after another just like environments do</li>
 * <li>the weather an environment sets, in data/flowing_fluids_gametest/test_environment, is set as each test starts</li>
 * <li>tests are named as Fabric API names them from 1.21.5, see {@link #testName}</li>
 * <li>Fabric API runs the tests of every mod, so as a {@code server} entrypoint, which runs once every mod has registered
 * its tests, this removes the tests of other mods in the dev environment (e.g. Create's on 1.20.1). NeoForge is told
 * to run only this mod's tests instead, as is Forge, see build.gradle.kts</li>
 * </ul>
 * From 1.21.5 this class has no tests, and Fabric API, ForgeGameTests or NeoForgeGameTests runs the test classes itself.
 */
public class LegacyGameTests
        //#if FABRIC
        implements DedicatedServerModInitializer
        //#endif
{

    /** @return the name Fabric API gives a test from 1.21.5, e.g. flow_tests_water_spreads_without_gaining_or_losing */
    public static String testName(Class<?> testClass, Method method) {
        return (testClass.getSimpleName() + "_" + method.getName())
                .replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    //#if FABRIC
    @Override
    public void onInitializeServer() {
        //#if MC < 12105
        //$$ GameTestRegistry.getAllTestFunctions().removeIf(test -> !TESTS.contains(test));
        //#endif
    }
    //#endif

    //#if MC < 12105
    //$$ /** the tests made here, every other test function is removed */
    //$$ private static final Set<TestFunction> TESTS = Collections.newSetFromMap(new IdentityHashMap<>());
    //$$
    //$$ @GameTestGenerator
    //$$ public Collection<TestFunction> tests() {
    //$$     List<TestFunction> tests = new ArrayList<>();
    //$$     for (FFGameTest instance : testInstances()) {
    //$$         for (Method method : instance.getClass().getDeclaredMethods()) {
    //$$             GameTest gameTest = method.getAnnotation(GameTest.class);
    //$$             if (gameTest == null) continue;
    //$$             tests.add(testFunction(instance, method, gameTest));
    //$$         }
    //$$     }
    //$$     TESTS.addAll(tests);
    //$$     return tests;
    //$$ }
    //$$
    //$$ /** @return an instance of every test class */
    //$$ private static List<FFGameTest> testInstances() {
    //#if FABRIC
    //$$     List<FFGameTest> instances = new ArrayList<>();
    //$$     for (EntrypointContainer<Object> container : FabricLoader.getInstance().getEntrypointContainers("fabric-gametest", Object.class)) {
    //$$         if (container.getEntrypoint() instanceof FFGameTest instance) instances.add(instance);
    //$$     }
    //$$     return instances;
    //#else
    //$$     return TestClasses.instances();
    //#endif
    //$$ }
    //$$
    //$$ private static TestFunction testFunction(FFGameTest instance, Method method, GameTest gameTest) {
    //$$     String name = testName(instance.getClass(), method);
    //$$     String weather = environmentWeather(gameTest.environment());
    //$$     String batch = gameTest.environment();
    //#if FORGE && MC >= 12100
    //$$     // from 1.21 Forge runs only the tests whose batch is named after an enabled namespace, or starts with it and a dot
    //$$     batch = TestClasses.MOD_ID + "." + batch;
    //#endif
    //$$     Consumer<GameTestHelper> function = helper -> {
    //$$         switch (weather) {
    //$$             case "rain" -> helper.getLevel().setWeatherParameters(0, 1000000, true, false);
    //$$             case "thunder" -> helper.getLevel().setWeatherParameters(0, 1000000, true, true);
    //$$             default -> helper.getLevel().setWeatherParameters(1000000, 0, false, false);
    //$$         }
    //$$         try {
    //$$             instance.invokeTestMethod(helper, method);
    //$$         } catch (InvocationTargetException e) {
    //$$             if (e.getTargetException() instanceof RuntimeException runtime) throw runtime;
    //$$             throw new RuntimeException("Failed to invoke test method", e);
    //$$         } catch (ReflectiveOperationException e) {
    //$$             throw new RuntimeException("Failed to invoke test method", e);
    //$$         }
    //$$     };
    //#if MC >= 12100
    //$$     return new TestFunction(batch, name, gameTest.structure(), gameTest.rotation(),
    //$$             gameTest.maxTicks(), gameTest.setupTicks(), gameTest.required(), gameTest.manualOnly(),
    //$$             gameTest.maxAttempts(), gameTest.requiredSuccesses(), gameTest.skyAccess(), function);
    //#else
    //$$     return new TestFunction(batch, name, gameTest.structure(), gameTest.rotation(),
    //$$             gameTest.maxTicks(), gameTest.setupTicks(), gameTest.required(),
    //$$             gameTest.requiredSuccesses(), gameTest.maxAttempts(), function);
    //#endif
    //$$ }
    //$$
    //$$ /** @return the weather the test environment sets, or "clear" for vanilla's default environment, which sets none */
    //$$ private static String environmentWeather(String environment) {
    //$$     if (environment.equals(FFGameTest.DEFAULT_ENVIRONMENT)) return "clear";
    //$$     String[] id = environment.split(":", 2);
    //$$     String path = "/data/" + id[0] + "/test_environment/" + id[1] + ".json";
    //$$     try (InputStream stream = LegacyGameTests.class.getResourceAsStream(path)) {
    //$$         if (stream == null) throw new IllegalStateException("missing test environment " + path);
    //$$         JsonObject json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
    //$$         if (!json.get("type").getAsString().equals("minecraft:weather")) {
    //$$             throw new IllegalStateException("only weather test environments can be run before 1.21.5: " + path);
    //$$         }
    //$$         return json.get("weather").getAsString();
    //$$     } catch (java.io.IOException e) {
    //$$         throw new RuntimeException(e);
    //$$     }
    //$$ }
    //#endif
}
