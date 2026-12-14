package net.fabricmc.fabric.api.gametest.v1;

//#if MC < 12105 || FORGE || NEOFORGE
//$$ import net.minecraft.world.level.block.Rotation;
//$$
//$$ import java.lang.annotation.ElementType;
//$$ import java.lang.annotation.Retention;
//$$ import java.lang.annotation.RetentionPolicy;
//$$ import java.lang.annotation.Target;
//$$
//$$ /**
//$$  * Only in the game tests of Forge, NeoForge, and of Fabric before 1.21.5, which have no Fabric API GameTest annotation: a
//$$  * copy of it, so the test classes are the same for every version and loader. Fabric does not know it, the tests are
//$$  * run by traben.flowing_fluids.gametest.LegacyGameTests, or by ForgeGameTests and NeoForgeGameTests.
//$$  */
//$$ @Retention(RetentionPolicy.RUNTIME)
//$$ @Target(ElementType.METHOD)
//$$ public @interface GameTest {
//$$     String environment() default "minecraft:default";
    //#if FORGE || NEOFORGE
    //$$ /** Fabric API's empty structure is not there, the test mod has its own copy, see TestClasses */
    //$$ String structure() default "flowing_fluids_gametest:empty";
    //#else
    //$$ String structure() default "fabric-gametest-api-v1:empty";
    //#endif
//$$     int maxTicks() default 20;
//$$     int setupTicks() default 0;
//$$     boolean required() default true;
//$$     Rotation rotation() default Rotation.NONE;
//$$     boolean manualOnly() default false;
//$$     int maxAttempts() default 1;
//$$     int requiredSuccesses() default 1;
//$$     boolean skyAccess() default false;
//$$ }
//#endif
