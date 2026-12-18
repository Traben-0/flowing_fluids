package traben.flowing_fluids.gametest;

import traben.flowing_fluids.config.FFConfig;

//#if TFC
//$$ import net.fabricmc.fabric.api.gametest.v1.GameTest;
//$$ import net.minecraft.gametest.framework.GameTestHelper;
//$$ import net.minecraft.world.level.block.Blocks;
//$$ import net.minecraft.world.level.material.FlowingFluid;
//$$
//$$ import static traben.flowing_fluids.gametest.InfiniteBiomeTests.*;
//$$ import static traben.flowing_fluids.gametest.TerraFirmaCraftTests.*;
//#endif

/**
 * TerraFirmaCraft's oceans are its own biomes, full of salt water rather than water, issue #129. They are infinite
 * water biomes, and salt water behaves as water in them, as in {@link InfiniteBiomeTests}, whose setups these share.
 * <p>
 * These run in their own environment, as {@link Site#setBiome} also sets the biome around a site, which would reach the
 * sites of {@link InfiniteBiomeTests}, which set vanilla's ocean. See {@link TerraFirmaCraftTests} for which versions
 * these exist in.
 */
public class TerraFirmaCraftInfiniteBiomeTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:tfc_infinite_biomes";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        InfiniteBiomeTests.configureInfiniteBiomes(config);
    }

    //#if TFC
    //$$ static Site oceanSite(GameTestHelper helper) {
    //$$     Site site = Site.raised(helper, ORIGIN_Y);
    //$$     site.setBiome(biome("ocean"));
    //$$     return site;
    //$$ }
    //$$
    //$$ @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    //$$ public void flowingSaltWaterBelowSeaLevelIsNotConsumed(GameTestHelper helper) {
    //$$     Site site = oceanSite(helper);
    //$$     FlowingFluid salt = saltWater();
    //$$     site.basin(3, 3, 2);
    //$$
    //$$     whenLit(site, 2, 1, 2, true)
    //$$             .thenExecute(() -> site.setFluid(2, 1, 2, salt, 8))
    //$$             .thenIdle(60)
    //$$             .thenExecute(() -> assertTrue(helper, exactTotal(site, salt) > 8,
    //$$                     "salt water should have spread without being used up, total is " + exactTotal(site, salt)
    //$$                             + " " + describe(site, 2, 1, 2)))
    //$$             .thenSucceed();
    //$$ }
    //$$
    //$$ @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    //$$ public void randomTickRefillsSaltWaterBelowSeaLevel(GameTestHelper helper) {
    //$$     Site site = oceanSite(helper);
    //$$     FlowingFluid salt = saltWater();
    //$$     site.basin(1, 1, 2);
    //$$
    //$$     whenLit(site, 1, 1, 1, true).thenExecute(() -> {
    //$$         site.setFluid(1, 1, 1, salt, 4);
    //$$         randomTick(site, 1, 1, 1);
    //$$         assertEquals(helper, 6, exactAmountAt(site, 1, 1, 1, salt), "salt water after a random tick " + describe(site, 1, 1, 1));
    //$$     }).thenSucceed();
    //$$ }
    //$$
    //$$ @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    //$$ public void randomTickDrainsSurfaceSaltWaterAtSeaLevel(GameTestHelper helper) {
    //$$     Site site = oceanSite(helper);
    //$$     FlowingFluid salt = saltWater();
    //$$     // a 1x1 column, open to the sky, its floor just below sea level
    //$$     site.fill(0, 0, 0, 2, SEA_Y + 1, 2, Blocks.STONE.defaultBlockState());
    //$$     site.fill(1, SEA_Y - 1, 1, 1, SEA_Y + 1, 1, Blocks.AIR.defaultBlockState());
    //$$
    //$$     whenLit(site, 1, SEA_Y, 1, true).thenExecute(() -> {
    //$$         site.setFluid(1, SEA_Y - 1, 1, salt, 8);
    //$$         site.setFluid(1, SEA_Y, 1, salt, 4);
    //$$         randomTick(site, 1, SEA_Y, 1);
    //$$         assertEquals(helper, 2, exactAmountAt(site, 1, SEA_Y, 1, salt), "salt water at sea level after a random tick " + describe(site, 1, SEA_Y, 1));
    //$$         assertEquals(helper, 8, exactAmountAt(site, 1, SEA_Y - 1, 1, salt), "sea below");
    //$$     }).thenSucceed();
    //$$ }
    //$$
    //$$ /**
    //$$  * River water stays where it flows from, with its current, as it isn't used up, rather than turning into still
    //$$  * water, which stopped TerraFirmaCraft's water wheels, issue #128.
    //$$  */
    //$$ @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    //$$ public void flowingRiverWaterKeepsItsCurrent(GameTestHelper helper) {
    //$$     Site site = oceanSite(helper);
    //$$     site.basin(3, 3, 2);
    //$$
    //$$     whenLit(site, 2, 1, 2, true)
    //$$             .thenExecute(() -> site.setBlock(2, 1, 2, riverWaterFlowing("e")))
    //$$             .thenIdle(60)
    //$$             .thenExecute(() -> {
    //$$                 assertTrue(helper, totalOfAnyFluid(site) > 8, "river water should have spread without being used up, total is "
    //$$                         + totalOfAnyFluid(site) + " " + describe(site, 2, 1, 2));
    //$$                 assertEquals(helper, riverWater(), site.fluidAt(2, 1, 2).getType(), "fluid the river water flowed from");
    //$$                 assertEquals(helper, "e", flowOf(site, 2, 1, 2), "current where the river water flowed from");
    //$$             })
    //$$             .thenSucceed();
    //$$ }
    //#endif
}
