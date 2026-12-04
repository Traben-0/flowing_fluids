package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * The ONLY_OUT waterlogged flow mode: water flows out of waterloggable blocks but never into them.
 * The same layouts as in {@link WaterloggedFlowTests}.
 */
public class WaterloggedOnlyOutTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:waterlogged_only_out";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.waterLogFlowModeV2 = FFConfig.WaterLogFlowMode.ONLY_OUT;
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void waterDoesNotFlowIntoWaterloggables(GameTestHelper helper) {
        FlowLayouts.waterNextToEmptySlab(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.runAfterDelay(150, () -> {
            assertEquals(helper, 0, FlowLayouts.slabWater(helper), "water in the slab");
            helper.succeed();
        });
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void waterFlowsOutOfWaterloggables(GameTestHelper helper) {
        FlowLayouts.fullSlabNextToEmptyChannel(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.succeedWhen(() -> assertTrue(helper, FlowLayouts.slabWater(helper) < 8, "the slab should have let water out"));
    }
}
