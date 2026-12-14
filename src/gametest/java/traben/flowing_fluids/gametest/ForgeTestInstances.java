package traben.flowing_fluids.gametest;

//#if FORGE && MC >= 12105
//$$ import com.google.gson.GsonBuilder;
//$$ import com.google.gson.JsonObject;
//$$ import net.fabricmc.fabric.api.gametest.v1.GameTest;
//$$
//$$ import java.io.IOException;
//$$ import java.nio.charset.StandardCharsets;
//$$ import java.nio.file.Files;
//$$ import java.nio.file.Path;
//$$
//$$ /**
//$$  * Run by the build, not the game, see the GAME TESTS region of build.gradle.kts: writes the test instance of every
//$$  * test, which Forge has no way to register in code, into the test mod's data, as
//$$  * {@code data/flowing_fluids_gametest/test_instance/<name>.json}. Each runs the test function of the same name, see
//$$  * {@link ForgeGameTests}. The test classes are only read, not initialized, as the game is not running.
//$$  */
//$$ public final class ForgeTestInstances {
//$$
//$$     private ForgeTestInstances() {}
//$$
//$$     /** @param args the resources directory to write the data into */
//$$     public static void main(String[] args) throws IOException {
//$$         Path dir = Path.of(args[0]).resolve("data/" + TestClasses.MOD_ID + "/test_instance");
//$$         Files.createDirectories(dir);
//$$         int count = 0;
//$$         for (Class<?> testClass : TestClasses.testClasses(false)) {
//$$             for (TestClasses.TestMethod method : TestClasses.testMethods(testClass)) {
//$$                 GameTest gameTest = method.gameTest();
//$$                 JsonObject json = new JsonObject();
//$$                 json.addProperty("type", "minecraft:function");
//$$                 json.addProperty("function", TestClasses.MOD_ID + ":" + method.name());
//$$                 json.addProperty("environment", gameTest.environment());
//$$                 json.addProperty("structure", gameTest.structure());
//$$                 json.addProperty("max_ticks", gameTest.maxTicks());
//$$                 json.addProperty("setup_ticks", gameTest.setupTicks());
//$$                 json.addProperty("required", gameTest.required());
//$$                 json.addProperty("rotation", gameTest.rotation().getSerializedName());
//$$                 json.addProperty("manual_only", gameTest.manualOnly());
//$$                 json.addProperty("max_attempts", gameTest.maxAttempts());
//$$                 json.addProperty("required_successes", gameTest.requiredSuccesses());
//$$                 json.addProperty("sky_access", gameTest.skyAccess());
//$$                 Files.writeString(dir.resolve(method.name() + ".json"),
//$$                         new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
//$$                 count++;
//$$             }
//$$         }
//$$         if (count == 0) throw new IllegalStateException("no game tests were found");
//$$         System.out.println("wrote " + count + " test instances to " + dir);
//$$     }
//$$ }
//#endif
