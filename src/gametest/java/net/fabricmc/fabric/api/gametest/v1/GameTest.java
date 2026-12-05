package net.fabricmc.fabric.api.gametest.v1;

//#if MC < 12105
//$$ import net.minecraft.world.level.block.Rotation;
//$$
//$$ import java.lang.annotation.ElementType;
//$$ import java.lang.annotation.Retention;
//$$ import java.lang.annotation.RetentionPolicy;
//$$ import java.lang.annotation.Target;
//$$
//$$ /**
//$$  * Only in the game tests of versions before 1.21.5, which Fabric API's GameTest annotation is not in: a copy of it,
//$$  * so the test classes are the same for every version. Fabric does not know it, the tests are run by
//$$  * traben.flowing_fluids.gametest.LegacyGameTests.
//$$  */
//$$ @Retention(RetentionPolicy.RUNTIME)
//$$ @Target(ElementType.METHOD)
//$$ public @interface GameTest {
//$$     String environment() default "minecraft:default";
//$$     String structure() default "fabric-gametest-api-v1:empty";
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
