package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * The ONLY_IN waterlogged flow mode: water flows into waterloggable blocks but never out of them.
 * The same layouts as in {@link WaterloggedFlowTests}.
 */
public class WaterloggedOnlyInTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:waterlogged_only_in";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.waterLogFlowModeV2 = FFConfig.WaterLogFlowMode.ONLY_IN;
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void waterFlowsIntoWaterloggables(GameTestHelper helper) {
        FlowLayouts.waterNextToEmptySlab(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.succeedWhen(() -> assertTrue(helper, FlowLayouts.slabWater(helper) > 0, "the slab should have taken in water"));
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void waterStaysInWaterloggables(GameTestHelper helper) {
        FlowLayouts.fullSlabNextToEmptyChannel(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.runAfterDelay(150, () -> {
            assertEquals(helper, 8, FlowLayouts.slabWater(helper), "water in the slab");
            helper.succeed();
        });
    }
}
