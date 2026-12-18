package traben.flowing_fluids.gametest;

//#if TFC
//$$ import net.fabricmc.fabric.api.gametest.v1.GameTest;
//$$ import net.minecraft.core.registries.BuiltInRegistries;
//$$ import net.minecraft.core.registries.Registries;
//$$ import net.minecraft.gametest.framework.GameTestHelper;
//$$ import net.minecraft.resources.ResourceKey;
//$$ import net.minecraft.world.level.biome.Biome;
//$$ import net.minecraft.world.level.block.Block;
//$$ import net.minecraft.world.level.block.Blocks;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.level.block.state.properties.Property;
//$$ import net.minecraft.world.level.material.FlowingFluid;
//$$ import net.minecraft.world.level.material.Fluid;
//$$ import net.minecraft.world.level.material.FluidState;
//$$ import net.minecraft.world.level.material.Fluids;
//$$ import traben.flowing_fluids.FFFluidUtils;
//$$ import traben.flowing_fluids.FlowingFluids;
//$$
//$$ import java.util.function.IntSupplier;
//#endif

/**
 * TerraFirmaCraft's fluids, see FFTerraFirmaCraft and MixinTFCMixingFluid. Issues #14, #128, #129 and #161.
 * <p>
 * TerraFirmaCraft is only built for Forge 1.20.1 and NeoForge 1.21.1, so these tests only exist there, and only its
 * game test runs load it, see COMPATIBILITY TEST MODS in build.gradle.kts. Its fluids and blocks are looked up by id,
 * as its classes differ between those versions.
 * <p>
 * Its fluids count as the same as each other in some ways and not others, see FFFluidUtils#isSame, so amounts here are
 * counted for each exact fluid, rather than with the shared helpers, which count any fluid that is the same.
 */
public class TerraFirmaCraftTests extends FFGameTest {

    //#if TFC
    //$$ static FlowingFluid fluid(String id) {
    //$$     Fluid fluid = BuiltInRegistries.FLUID.get(FFFluidUtils.res("tfc", id));
    //$$     if (!(fluid instanceof FlowingFluid flowing)) throw new IllegalStateException("tfc:" + id + " is not a flowing fluid: " + fluid);
    //$$     return flowing;
    //$$ }
    //$$
    //$$ static Block block(String id) {
    //$$     Block block = BuiltInRegistries.BLOCK.get(FFFluidUtils.res("tfc", id));
    //$$     if (block == Blocks.AIR) throw new IllegalStateException("tfc:" + id + " is not a block");
    //$$     return block;
    //$$ }
    //$$
    //$$ static FlowingFluid saltWater() {
    //$$     return fluid("salt_water");
    //$$ }
    //$$
    //$$ static FlowingFluid springWater() {
    //$$     return fluid("spring_water");
    //$$ }
    //$$
    //$$ /** Brine, one of TerraFirmaCraft's water like fluids that doesn't behave as water. */
    //$$ static FlowingFluid brine() {
    //$$     return fluid("brine");
    //$$ }
    //$$
    //$$ static FlowingFluid riverWater() {
    //$$     return fluid("river_water");
    //$$ }
    //$$
    //$$ /** @return a block of river water with its current flowing this way, e.g. "e" for east */
    //$$ static BlockState riverWaterFlowing(String flow) {
    //$$     // its block isn't registered under the fluid's id, so it comes from the fluid
    //$$     return withValue(riverWater().defaultFluidState().createLegacyBlock(), "flow", flow);
    //$$ }
    //$$
    //$$ /** @return the river current of a block, or null if it has none, e.g. plain water */
    //$$ static String flowOf(Site site, int x, int y, int z) {
    //$$     BlockState state = site.level().getBlockState(site.abs(x, y, z));
    //$$     Property<?> flow = state.getBlock().getStateDefinition().getProperty("flow");
    //$$     return flow == null ? null : valueName(state, flow);
    //$$ }
    //$$
    //$$ private static <T extends Comparable<T>> BlockState withValue(BlockState state, String propertyName, String valueName) {
    //$$     @SuppressWarnings("unchecked")
    //$$     Property<T> property = (Property<T>) state.getBlock().getStateDefinition().getProperty(propertyName);
    //$$     if (property == null) throw new IllegalStateException(state + " has no property " + propertyName);
    //$$     return state.setValue(property, property.getValue(valueName).orElseThrow());
    //$$ }
    //$$
    //$$ private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
    //$$     return property.getName(state.getValue(property));
    //$$ }
    //$$
    //$$ /** @return the amount of exactly this fluid at the position, its source and flowing forms counting as one */
    //$$ static int exactAmountAt(Site site, int x, int y, int z, Fluid fluid) {
    //$$     FluidState state = site.fluidAt(x, y, z);
    //$$     return !state.isEmpty() && FFFluidUtils.sourceOf(state.getType()) == FFFluidUtils.sourceOf(fluid) ? state.getAmount() : 0;
    //$$ }
    //$$
    //$$ /** @return the total amount of exactly this fluid in the whole site */
    //$$ static int exactTotal(Site site, Fluid fluid) {
    //$$     int total = 0;
    //$$     for (int x = 0; x < SIZE; x++) for (int y = 0; y < SIZE; y++) for (int z = 0; z < SIZE; z++) {
    //$$         total += exactAmountAt(site, x, y, z, fluid);
    //$$     }
    //$$     return total;
    //$$ }
    //$$
    //$$ /** @return the total amount of every fluid in the whole site */
    //$$ static int totalOfAnyFluid(Site site) {
    //$$     int total = 0;
    //$$     for (int x = 0; x < SIZE; x++) for (int y = 0; y < SIZE; y++) for (int z = 0; z < SIZE; z++) {
    //$$         total += site.fluidAt(x, y, z).getAmount();
    //$$     }
    //$$     return total;
    //$$ }
    //$$
    //$$ /** @return how many blocks of the site hold some of exactly this fluid */
    //$$ static int blocksHoldingExactly(Site site, Fluid fluid) {
    //$$     int count = 0;
    //$$     for (int x = 0; x < SIZE; x++) for (int y = 0; y < SIZE; y++) for (int z = 0; z < SIZE; z++) {
    //$$         if (exactAmountAt(site, x, y, z, fluid) > 0) count++;
    //$$     }
    //$$     return count;
    //$$ }
    //$$
    //$$ /** Fails the test on the first tick the total differs from {@code expected}. */
    //$$ static void assertEveryTick(GameTestHelper helper, IntSupplier total, int expected, String what) {
    //$$     helper.onEachTick(() -> assertEquals(helper, expected, total.getAsInt(), what + " at tick " + helper.getTick()));
    //$$ }
    //$$
    //$$ /** A 1x1 shaft with stone walls from y=1 to y=4, on a stone floor at y=0, at x=1..3, z=1..3. */
    //$$ static void shaft(Site site) {
    //$$     site.fill(0, 0, 0, 2, 5, 2, Blocks.STONE.defaultBlockState());
    //$$     site.fill(1, 1, 1, 1, 5, 1, Blocks.AIR.defaultBlockState());
    //$$ }
    //$$
    //$$ //region finite flow, issues #14 and #161
    //$$
    //$$ /** A basin of the fluid that spreads out, the total never changing, as TerraFirmaCraft's own tick would add fluid. */
    //$$ private static void spreadsWithoutGainingOrLosing(GameTestHelper helper, Fluid fluid) {
    //$$     Site site = Site.of(helper);
    //$$     site.basin(5, 5, 2);
    //$$     site.setFluid(3, 1, 3, fluid, 8);
    //$$     assertEveryTick(helper, () -> exactTotal(site, fluid), 8, "total " + name(fluid));
    //$$
    //$$     helper.runAfterDelay(150, () -> {
    //$$         assertTrue(helper, blocksHoldingExactly(site, fluid) > 1, name(fluid) + " should have spread out of its block");
    //$$         helper.succeed();
    //$$     });
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 200)
    //$$ public void saltWaterSpreadsWithoutGainingOrLosing(GameTestHelper helper) {
    //$$     spreadsWithoutGainingOrLosing(helper, saltWater());
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 200)
    //$$ public void springWaterSpreadsWithoutGainingOrLosing(GameTestHelper helper) {
    //$$     spreadsWithoutGainingOrLosing(helper, springWater());
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 200)
    //$$ public void brineSpreadsWithoutGainingOrLosing(GameTestHelper helper) {
    //$$     spreadsWithoutGainingOrLosing(helper, brine());
    //$$ }
    //$$
    //$$ @GameTest(maxTicks = 200)
    //$$ public void saltWaterLevelsOutAlongTheChannel(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     FlowingFluid salt = saltWater();
    //$$     site.basin(4, 1, 2);
    //$$     site.setFluid(1, 1, 1, salt, 8);
    //$$     assertEveryTick(helper, () -> exactTotal(site, salt), 8, "total salt water");
    //$$
    //$$     helper.runAfterDelay(150, () -> {
    //$$         int min = Integer.MAX_VALUE, max = 0;
    //$$         StringBuilder levels = new StringBuilder();
    //$$         for (int x = 1; x <= 4; x++) {
    //$$             int amount = exactAmountAt(site, x, 1, 1, salt);
    //$$             min = Math.min(min, amount);
    //$$             max = Math.max(max, amount);
    //$$             levels.append(amount).append(' ');
    //$$         }
    //$$         assertTrue(helper, max - min <= 1, "channel should be level within 1, but was: " + levels.toString().trim());
    //$$         helper.succeed();
    //$$     });
    //$$ }
    //$$
    //$$ /** Water's settings apply to the fluids that behave as water, see MixinTFCWaterSettings. */
    //$$ @GameTest
    //$$ public void saltWaterUsesWatersTickDelay(GameTestHelper helper) {
    //$$     var level = helper.getLevel();
    //$$     assertEquals(helper, Fluids.WATER.getTickDelay(level), saltWater().getTickDelay(level), "salt water's tick delay");
    //$$     assertEquals(helper, Fluids.WATER.getTickDelay(level), springWater().getTickDelay(level), "spring water's tick delay");
    //$$     assertEquals(helper, FlowingFluids.config.waterTickDelay, saltWater().getTickDelay(level), "salt water's tick delay");
    //$$     helper.succeed();
    //$$ }
    //$$
    //$$ //endregion
    //$$
    //$$ //region which fluids are the same
    //$$
    //$$ @GameTest
    //$$ public void saltAndSpringWaterBehaveAsWater(GameTestHelper helper) {
    //$$     assertTrue(helper, FFFluidUtils.isWaterLike(saltWater()), "salt water should behave as water");
    //$$     assertTrue(helper, FFFluidUtils.isWaterLike(springWater()), "spring water should behave as water");
    //$$     assertTrue(helper, FFFluidUtils.isWaterLike(riverWater()), "river water should behave as water");
    //$$     assertTrue(helper, !FFFluidUtils.isWaterLike(brine()), "brine should not behave as water");
    //$$     assertTrue(helper, FFFluidUtils.isWater(riverWater()), "river water is fresh water");
    //$$     assertTrue(helper, !FFFluidUtils.isWater(saltWater()), "salt water is not fresh water");
    //$$     assertTrue(helper, FFFluidUtils.isSame(saltWater(), Fluids.WATER), "salt water should mix with water");
    //$$     helper.succeed();
    //$$ }
    //$$
    //$$ /**
    //$$  * TerraFirmaCraft's fluids answer whether they are the same as another fluid differently each way, from 1.21 its
    //$$  * brine says it is the same as water, while water says it isn't, the mod must give the same answer either way.
    //$$  */
    //$$ @GameTest
    //$$ public void sameFluidDoesNotDependOnTheOrder(GameTestHelper helper) {
    //$$     Fluid[] fluids = {Fluids.WATER, Fluids.FLOWING_WATER, Fluids.LAVA, saltWater(), springWater(), brine(), riverWater(), fluid("lye")};
    //$$     for (Fluid a : fluids) {
    //$$         for (Fluid b : fluids) {
    //$$             assertEquals(helper, FFFluidUtils.isSame(a, b), FFFluidUtils.isSame(b, a),
    //$$                     "whether " + name(a) + " and " + name(b) + " are the same, each way");
    //$$         }
    //$$     }
    //$$     helper.succeed();
    //$$ }
    //$$
    //$$ /** Salt water falling onto partial fresh water settles with it, rather than replacing it, losing the rest. */
    //$$ @GameTest(maxTicks = 100)
    //$$ public void saltWaterFallsOntoWaterWithoutLosingEither(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     shaft(site);
    //$$     site.setFluid(1, 1, 1, Fluids.WATER, 4);
    //$$     site.setFluid(1, 3, 1, saltWater(), 8);
    //$$     assertEveryTick(helper, () -> totalOfAnyFluid(site), 12, "total of all fluids");
    //$$
    //$$     helper.runAfterDelay(60, () -> {
    //$$         assertEquals(helper, 8, site.fluidAt(1, 1, 1).getAmount(), "fluid at the bottom of the shaft");
    //$$         assertEquals(helper, 4, site.fluidAt(1, 2, 1).getAmount(), "fluid above it");
    //$$         helper.succeed();
    //$$     });
    //$$ }
    //$$
    //$$ /** Fresh water falling onto partial salt water settles with it, rather than replacing it, losing the rest. */
    //$$ @GameTest(maxTicks = 100)
    //$$ public void waterFallsOntoSaltWaterWithoutLosingEither(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     shaft(site);
    //$$     site.setFluid(1, 1, 1, saltWater(), 4);
    //$$     site.setFluid(1, 3, 1, Fluids.WATER, 8);
    //$$     assertEveryTick(helper, () -> totalOfAnyFluid(site), 12, "total of all fluids");
    //$$
    //$$     helper.runAfterDelay(60, () -> {
    //$$         assertEquals(helper, 8, site.fluidAt(1, 1, 1).getAmount(), "fluid at the bottom of the shaft");
    //$$         assertEquals(helper, 4, site.fluidAt(1, 2, 1).getAmount(), "fluid above it");
    //$$         helper.succeed();
    //$$     });
    //$$ }
    //$$
    //$$ /** Fresh water falling into a full salt water sea stays on top, rather than replacing it, losing all of it. */
    //$$ @GameTest(maxTicks = 100)
    //$$ public void waterFallsOntoFullSaltWaterWithoutReplacingIt(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     shaft(site);
    //$$     FlowingFluid salt = saltWater();
    //$$     site.setFluid(1, 1, 1, salt, 8);
    //$$     site.setFluid(1, 3, 1, Fluids.WATER, 8);
    //$$     assertEveryTick(helper, () -> totalOfAnyFluid(site), 16, "total of all fluids");
    //$$
    //$$     helper.runAfterDelay(60, () -> {
    //$$         assertEquals(helper, 8, exactAmountAt(site, 1, 1, 1, salt), "salt water at the bottom of the shaft");
    //$$         assertEquals(helper, 8, site.fluidAt(1, 2, 1).getAmount(), "fresh water resting on it");
    //$$         helper.succeed();
    //$$     });
    //$$ }
    //$$
    //$$ //endregion
    //$$
    //$$ //region blocks holding fluids
    //$$
    //$$ /**
    //$$  * Vanilla's waterloggable blocks only hold water, salt water would become fresh water inside them, so it doesn't
    //$$  * flow in, see FFWaterlogging#canHold.
    //$$  */
    //$$ @GameTest(maxTicks = 100)
    //$$ public void saltWaterDoesNotFlowIntoWaterloggableBlocks(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     FlowingFluid salt = saltWater();
    //$$     site.basin(2, 1, 2);
    //$$     site.setBlock(2, 1, 1, Blocks.OAK_FENCE.defaultBlockState());
    //$$     site.setFluid(1, 1, 1, salt, 8);
    //$$     assertEveryTick(helper, () -> exactTotal(site, salt), 8, "total salt water");
    //$$
    //$$     helper.runAfterDelay(40, () -> {
    //$$         assertTrue(helper, site.fluidAt(2, 1, 1).isEmpty(), "the fence should hold no fluid, but held " + site.fluidAt(2, 1, 1));
    //$$         assertEquals(helper, 8, exactAmountAt(site, 1, 1, 1, salt), "salt water beside the fence");
    //$$         helper.succeed();
    //$$     });
    //$$ }
    //$$
    //$$ /**
    //$$  * TerraFirmaCraft's blocks hold its fluids in their own property, full or empty, like waterloggable blocks before
    //$$  * leveled waterlogging, a full block of salt water falls into thatch, a partial one can't.
    //$$  */
    //$$ @GameTest(maxTicks = 100)
    //$$ public void saltWaterFillsThatchOnlyAsAFullBlock(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     FlowingFluid salt = saltWater();
    //$$     BlockState thatch = block("thatch").defaultBlockState();
    //$$     // two shafts, at x=1 and x=4
    //$$     site.fill(0, 0, 0, 5, 4, 2, Blocks.STONE.defaultBlockState());
    //$$     site.fill(1, 2, 1, 1, 4, 1, Blocks.AIR.defaultBlockState());
    //$$     site.fill(4, 2, 1, 4, 4, 1, Blocks.AIR.defaultBlockState());
    //$$     site.setBlock(1, 1, 1, thatch);
    //$$     site.setBlock(4, 1, 1, thatch);
    //$$     site.setFluid(1, 2, 1, salt, 8);
    //$$     site.setFluid(4, 2, 1, salt, 4);
    //$$     assertEveryTick(helper, () -> exactTotal(site, salt), 12, "total salt water");
    //$$
    //$$     helper.runAfterDelay(40, () -> {
    //$$         assertEquals(helper, 8, exactAmountAt(site, 1, 1, 1, salt), "salt water in the thatch below the full block");
    //$$         assertEquals(helper, 0, exactAmountAt(site, 1, 2, 1, salt), "salt water left above it");
    //$$         assertEquals(helper, 0, exactAmountAt(site, 4, 1, 1, salt), "salt water in the thatch below the partial block");
    //$$         assertEquals(helper, 4, exactAmountAt(site, 4, 2, 1, salt), "salt water left above it");
    //$$         helper.succeed();
    //$$     });
    //$$ }
    //$$
    //$$ //endregion
    //$$
    //$$ //region river water, issue #128
    //$$
    //$$ /** A full block of water placed next to river water takes on its current, as TerraFirmaCraft's spreading does. */
    //$$ @GameTest
    //$$ public void fullWaterNextToRiverWaterTakesOnItsCurrent(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     site.basin(3, 1, 2);
    //$$     site.setBlock(1, 1, 1, riverWaterFlowing("e"));
    //$$     site.setBlock(3, 1, 1, riverWaterFlowing("e"));
    //$$
    //$$     FFFluidUtils.setFluidStateAtPosToNewAmount(helper.getLevel(), site.abs(2, 1, 1), Fluids.WATER, 8);
    //$$
    //$$     assertEquals(helper, riverWater(), site.fluidAt(2, 1, 1).getType(), "fluid between the river water");
    //$$     assertEquals(helper, "e", flowOf(site, 2, 1, 1), "current between the river water");
    //$$     helper.succeed();
    //$$ }
    //$$
    //$$ @GameTest
    //$$ public void fullWaterAwayFromRiverWaterStaysWater(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     site.basin(3, 1, 2);
    //$$
    //$$     FFFluidUtils.setFluidStateAtPosToNewAmount(helper.getLevel(), site.abs(2, 1, 1), Fluids.WATER, 8);
    //$$
    //$$     assertEquals(helper, Fluids.WATER, site.fluidAt(2, 1, 1).getType(), "fluid away from river water");
    //$$     helper.succeed();
    //$$ }
    //$$
    //$$ /**
    //$$  * River water always holds a full block, so as it flows sideways it becomes plain flowing water, but where water
    //$$  * fills a block beside the river, it takes on the river's current, rather than being still water in the river.
    //$$  */
    //$$ @GameTest(maxTicks = 100)
    //$$ public void waterFallingIntoARiverTakesOnItsCurrent(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     // a 1 wide river channel along x at y=1, with a gap at x=2 that a full block of water falls into from y=2
    //$$     site.basin(3, 1, 3);
    //$$     site.setBlock(1, 2, 1, Blocks.STONE.defaultBlockState());
    //$$     site.setBlock(3, 2, 1, Blocks.STONE.defaultBlockState());
    //$$     // placed first, so it falls before the river levels out into the gap, either way the channel ends up full
    //$$     site.setFluid(2, 2, 1, Fluids.WATER, 8);
    //$$     site.setBlock(1, 1, 1, riverWaterFlowing("e"));
    //$$     site.setBlock(3, 1, 1, riverWaterFlowing("e"));
    //$$     assertEveryTick(helper, () -> totalOfAnyFluid(site), 24, "total of all fluids");
    //$$
    //$$     helper.runAfterDelay(20, () -> {
    //$$         assertEquals(helper, riverWater(), site.fluidAt(2, 1, 1).getType(), "fluid between the river water");
    //$$         assertEquals(helper, "e", flowOf(site, 2, 1, 1), "current between the river water");
    //$$         helper.succeed();
    //$$     });
    //$$ }
    //$$
    //$$ //endregion
    //$$
    //$$ //region biomes, issue #129
    //$$
    //$$ static ResourceKey<Biome> biome(String id) {
    //$$     return ResourceKey.create(Registries.BIOME, FFFluidUtils.res("tfc", id));
    //$$ }
    //$$
    //$$ @GameTest
    //$$ public void oceansRiversAndShoresAreInfiniteBiomes(GameTestHelper helper) {
    //$$     for (String id : new String[]{"ocean", "deep_ocean", "river", "shore"}) {
    //$$         assertTrue(helper, FFFluidUtils.matchInfiniteBiomes(Site.biome(helper.getLevel(), biome(id))), "tfc:" + id + " should be an infinite water biome");
    //$$     }
    //$$     assertTrue(helper, !FFFluidUtils.matchInfiniteBiomes(Site.biome(helper.getLevel(), biome("plains"))), "tfc:plains should not be an infinite water biome");
    //$$     helper.succeed();
    //$$ }
    //$$
    //$$ //endregion
    //#endif
}
