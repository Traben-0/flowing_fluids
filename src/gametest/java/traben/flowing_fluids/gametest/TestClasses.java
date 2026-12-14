package traben.flowing_fluids.gametest;

//#if FORGE || NEOFORGE
//$$ import com.google.gson.JsonElement;
//$$ import com.google.gson.JsonObject;
//$$ import com.google.gson.JsonParser;
//$$ import net.fabricmc.fabric.api.gametest.v1.GameTest;
//$$
//$$ import java.io.IOException;
//$$ import java.io.InputStreamReader;
//$$ import java.lang.reflect.Method;
//$$ import java.net.URL;
//$$ import java.nio.charset.StandardCharsets;
//$$ import java.util.ArrayList;
//$$ import java.util.Collections;
//$$ import java.util.Enumeration;
//$$ import java.util.List;
//$$
//$$ /**
//$$  * The test classes on Forge and NeoForge, which run the same test classes as on Fabric. They are found from the
//$$  * {@code fabric-gametest} entrypoints of the test mod's fabric.mod.json, so that stays the one list of test classes.
//$$  * <p>
//$$  * Tests are named as Fabric API names them, see {@link LegacyGameTests#testName}, and run in the structure
//$$  * flowing_fluids_gametest:empty, a copy of Fabric API's empty structure. See ForgeGameTests and NeoForgeGameTests for
//$$  * how each loader runs them.
//$$  */
//$$ public final class TestClasses {
//$$
//$$     public static final String MOD_ID = "flowing_fluids_gametest";
//$$
//$$     /** a test method of a test class */
//$$     public record TestMethod(String name, Class<?> testClass, Method method, GameTest gameTest) {}
//$$
//$$     private static List<FFGameTest> instances;
//$$
//$$     private TestClasses() {}
//$$
//$$     /** @return an instance of every test class, in the order of fabric.mod.json */
//$$     public static synchronized List<FFGameTest> instances() {
//$$         if (instances == null) {
//$$             List<FFGameTest> list = new ArrayList<>();
//$$             for (Class<?> testClass : testClasses(true)) {
//$$                 try {
//$$                     list.add((FFGameTest) testClass.getConstructor().newInstance());
//$$                 } catch (ReflectiveOperationException e) {
//$$                     throw new RuntimeException("could not create test class " + testClass.getName(), e);
//$$                 }
//$$             }
//$$             instances = Collections.unmodifiableList(list);
//$$         }
//$$         return instances;
//$$     }
//$$
//$$     /** runs the test method of the test class instance */
//$$     public static void run(FFGameTest instance, Method method, net.minecraft.gametest.framework.GameTestHelper helper) {
//$$         try {
//$$             instance.invokeTestMethod(helper, method);
//$$         } catch (java.lang.reflect.InvocationTargetException e) {
//$$             if (e.getTargetException() instanceof RuntimeException runtime) throw runtime;
//$$             throw new RuntimeException("Failed to invoke test method", e);
//$$         } catch (ReflectiveOperationException e) {
//$$             throw new RuntimeException("Failed to invoke test method", e);
//$$         }
//$$     }
//$$
//$$     /** @return every test method of the test class */
//$$     public static List<TestMethod> testMethods(Class<?> testClass) {
//$$         List<TestMethod> methods = new ArrayList<>();
//$$         for (Method method : testClass.getDeclaredMethods()) {
//$$             GameTest gameTest = method.getAnnotation(GameTest.class);
//$$             if (gameTest == null) continue;
//$$             methods.add(new TestMethod(LegacyGameTests.testName(testClass, method), testClass, method, gameTest));
//$$         }
//$$         return methods;
//$$     }
//$$
//$$     /**
//$$      * @param initialize whether to initialize the classes, which is left out when the game is not running, see
//$$      *                   ForgeTestInstances
//$$      * @return every {@code fabric-gametest} entrypoint that is a test class, in the order of the test mod's fabric.mod.json
//$$      */
//$$     public static List<Class<?>> testClasses(boolean initialize) {
//$$         List<Class<?>> classes = new ArrayList<>();
//$$         ClassLoader loader = TestClasses.class.getClassLoader();
//$$         for (JsonElement entrypoint : fabricModJson().getAsJsonObject("entrypoints").getAsJsonArray("fabric-gametest")) {
//$$             try {
//$$                 Class<?> testClass = Class.forName(entrypoint.getAsString(), initialize, loader);
//$$                 if (FFGameTest.class.isAssignableFrom(testClass)) classes.add(testClass);
//$$             } catch (ClassNotFoundException e) {
//$$                 throw new RuntimeException("could not find test class " + entrypoint, e);
//$$             }
//$$         }
//$$         return classes;
//$$     }
//$$
    //#if MC < 12105
    //$$
    //$$ /**
    //$$  * Sets up the JUnit style report from the {@code flowing_fluids_gametest.report} property, see build.gradle.kts.
    //$$  * From 1.21.5 the game test server writes it itself, when given --report.
    //$$  */
    //$$ public static void setUpReport() {
    //$$     String report = System.getProperty("flowing_fluids_gametest.report");
    //$$     if (report == null) return;
    //$$     try {
    //$$         net.minecraft.gametest.framework.GlobalTestReporter.replaceWith(
    //$$                 new net.minecraft.gametest.framework.JUnitLikeTestReporter(new java.io.File(report)));
    //$$     } catch (javax.xml.parsers.ParserConfigurationException e) {
    //$$         throw new RuntimeException("could not set up the game test report", e);
    //$$     }
    //$$ }
    //#endif
//$$
//$$     /** @return the test mod's fabric.mod.json, the main mod has one too */
//$$     private static JsonObject fabricModJson() {
//$$         try {
//$$             Enumeration<URL> urls = TestClasses.class.getClassLoader().getResources("fabric.mod.json");
//$$             while (urls.hasMoreElements()) {
//$$                 try (InputStreamReader reader = new InputStreamReader(urls.nextElement().openStream(), StandardCharsets.UTF_8)) {
//$$                     JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
//$$                     if (json.get("id").getAsString().equals(MOD_ID)) return json;
//$$                 }
//$$             }
//$$         } catch (IOException e) {
//$$             throw new RuntimeException(e);
//$$         }
//$$         throw new IllegalStateException("the test mod's fabric.mod.json was not found");
//$$     }
//$$ }
//#endif
