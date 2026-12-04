package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * With flowToEdges off, water at the drop-off amount (1) stays where it is, rather than seeking out a nearby edge.
 * The same layouts as in {@link FlowTests}, where they drain with it on.
 */
public class EdgeFlowOffTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:edge_flow_off";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.flowToEdges = false;
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 300)
    public void basinWithHoleKeepsPuddles(GameTestHelper helper) {
        FlowLayouts.basinWithHole(helper);
        assertConservedEveryTick(helper, Fluids.WATER, FlowLayouts.BASIN_WITH_HOLE_WATER);

        helper.runAfterDelay(250, () -> {
            assertTrue(helper, FlowLayouts.upperBasinWater(helper) > 0, "some puddles should be left in the upper basin");
            helper.succeed();
        });
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void puddleStaysOnTheLedge(GameTestHelper helper) {
        FlowLayouts.puddleNearLedge(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 1);

        helper.runAfterDelay(150, () -> {
            assertEquals(helper, 1, FlowLayouts.puddleStart(helper), "puddle where it started");
            helper.succeed();
        });
    }
}
