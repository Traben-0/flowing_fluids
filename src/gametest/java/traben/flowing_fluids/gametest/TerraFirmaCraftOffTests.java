package traben.flowing_fluids.gametest;

import traben.flowing_fluids.config.FFConfig;

//#if TFC
//$$ import net.fabricmc.fabric.api.gametest.v1.GameTest;
//$$ import net.minecraft.gametest.framework.GameTestHelper;
//$$ import net.minecraft.world.level.biome.Biomes;
//$$ import net.minecraft.world.level.material.FlowingFluid;
//$$ import net.minecraft.world.level.material.Fluids;
//$$ import traben.flowing_fluids.FFFluidUtils;
//$$ import traben.flowing_fluids.FFTerraFirmaCraft;
//$$
//$$ import static traben.flowing_fluids.gametest.TerraFirmaCraftTests.*;
//#endif

/**
 * With tfc_enableCompat off, none of the TerraFirmaCraft compatibility is used, see FFTerraFirmaCraft#active: its
 * fluids flow by its own tick, as infinite fluids, and its biomes aren't infinite water biomes. See
 * {@link TerraFirmaCraftTests} for the same with it on, and for which versions these exist in.
 */
public class TerraFirmaCraftOffTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:tfc_off";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.tfc_enableCompat = false;
    }

    //#if TFC
    //$$ @GameTest(environment = ENVIRONMENT)
    //$$ public void compatibilityIsInactive(GameTestHelper helper) {
    //$$     assertTrue(helper, !FFTerraFirmaCraft.active(), "TerraFirmaCraft compatibility should be inactive");
    //$$     helper.succeed();
    //$$ }
    //$$
    //$$ /** TerraFirmaCraft's own tick spreads a source without using it up, as vanilla water does. */
    //$$ @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    //$$ public void saltWaterSourceSpreadsByItsOwnTick(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     FlowingFluid salt = saltWater();
    //$$     site.basin(5, 5, 2);
    //$$     site.setFluid(3, 1, 3, salt, 8);
    //$$
    //$$     helper.succeedWhen(() -> {
    //$$         assertEquals(helper, 25, blocksHoldingExactly(site, salt), "blocks holding salt water");
    //$$         assertTrue(helper, site.fluidAt(3, 1, 3).isSource(), "the salt water source should still be a source");
    //$$     });
    //$$ }
    //$$
    //$$ @GameTest(environment = ENVIRONMENT)
    //$$ public void itsBiomesAreNotInfiniteBiomes(GameTestHelper helper) {
    //$$     for (String id : new String[]{"ocean", "river", "shore"}) {
    //$$         assertTrue(helper, !FFFluidUtils.matchInfiniteBiomes(Site.biome(helper.getLevel(), biome(id))), "tfc:" + id + " should not be an infinite water biome");
    //$$     }
    //$$     assertTrue(helper, FFFluidUtils.matchInfiniteBiomes(Site.biome(helper.getLevel(), Biomes.OCEAN)), "vanilla's ocean should still be an infinite water biome");
    //$$     helper.succeed();
    //$$ }
    //$$
    //$$ @GameTest(environment = ENVIRONMENT)
    //$$ public void fullWaterNextToRiverWaterStaysWater(GameTestHelper helper) {
    //$$     Site site = Site.of(helper);
    //$$     site.basin(3, 1, 2);
    //$$     site.setBlock(1, 1, 1, riverWaterFlowing("e"));
    //$$     site.setBlock(3, 1, 1, riverWaterFlowing("e"));
    //$$
    //$$     FFFluidUtils.setFluidStateAtPosToNewAmount(helper.getLevel(), site.abs(2, 1, 1), Fluids.WATER, 8);
    //$$
    //$$     assertEquals(helper, Fluids.WATER, site.fluidAt(2, 1, 1).getType(), "fluid between the river water");
    //$$     helper.succeed();
    //$$ }
    //#endif
}
