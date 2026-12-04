package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * With a shorter water flow distance, water only looks that far for an edge to flow towards.
 * The same layout as in {@link FlowTests}, where the default distance reaches it.
 */
public class ShortFlowDistanceTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:short_flow_distance";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.waterFlowDistance = 2;
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void puddleIgnoresHoleBeyondFlowDistance(GameTestHelper helper) {
        // the hole is 3 blocks away
        FlowLayouts.puddleNearHole(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 1);

        helper.runAfterDelay(150, () -> {
            assertEquals(helper, 1, FlowLayouts.puddleStart(helper), "puddle where it started");
            helper.succeed();
        });
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void puddleStillFindsTheCloserLedge(GameTestHelper helper) {
        // the ledge is 2 blocks away, within the shorter distance
        FlowLayouts.puddleNearLedge(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 1);

        helper.succeedWhen(() -> assertEquals(helper, 1, Site.of(helper).totalFluid(1, 1, 1, 5, 1, 1, Fluids.WATER),
                "water on the channel floor below the ledge"));
    }
}
