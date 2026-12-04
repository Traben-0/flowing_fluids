package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Fluids flowing on their own over many ticks. The core promise of the mod is that fluid is finite, so these check
 * that the total amount never changes on any tick while it flows, then that it ended up where it should.
 */
public class FlowTests extends FFGameTest {

    @GameTest(maxTicks = 200)
    public void waterSpreadsWithoutGainingOrLosing(GameTestHelper helper) {
        basin(helper, 5, 5, 2);
        setFluid(helper, 3, 1, 3, Fluids.WATER, 8);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.runAfterDelay(150, () -> {
            assertTrue(helper, blocksHolding(helper, Fluids.WATER) > 1, "water should have spread out of its block");
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 200)
    public void waterLevelsOutAlongTheChannel(GameTestHelper helper) {
        basin(helper, 4, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 8);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.runAfterDelay(150, () -> {
            int min = Integer.MAX_VALUE, max = 0;
            StringBuilder levels = new StringBuilder();
            for (int x = 1; x <= 4; x++) {
                int amount = amountAt(helper, x, 1, 1, Fluids.WATER);
                min = Math.min(min, amount);
                max = Math.max(max, amount);
                levels.append(amount).append(' ');
            }
            assertTrue(helper, max - min <= 1, "channel should be level within 1, but was: " + levels.toString().trim());
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void waterFallsToTheBottomOfTheShaft(GameTestHelper helper) {
        // a sealed 1x1 shaft from y=1 to y=5
        fill(helper, 0, 0, 0, 2, 6, 2, Blocks.STONE.defaultBlockState());
        fill(helper, 1, 1, 1, 1, 5, 1, Blocks.AIR.defaultBlockState());
        setFluid(helper, 1, 5, 1, Fluids.WATER, 8);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.runAfterDelay(60, () -> {
            assertEquals(helper, 8, amountAt(helper, 1, 1, 1, Fluids.WATER), "water at the bottom of the shaft");
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 400)
    public void basinWithHoleDrainsCompletely(GameTestHelper helper) {
        // the last puddles of 1 only find the hole by flowing to edges, see EdgeFlowOffTests for the opposite
        FlowLayouts.basinWithHole(helper);
        assertConservedEveryTick(helper, Fluids.WATER, FlowLayouts.BASIN_WITH_HOLE_WATER);

        helper.succeedWhen(() -> assertEquals(helper, 0, FlowLayouts.upperBasinWater(helper), "water left in the upper basin"));
    }

    @GameTest(maxTicks = 200)
    public void puddleFlowsOffTheLedge(GameTestHelper helper) {
        FlowLayouts.puddleNearLedge(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 1);

        helper.succeedWhen(() -> assertEquals(helper, 1, Site.of(helper).totalFluid(1, 1, 1, 5, 1, 1, Fluids.WATER),
                "water on the channel floor below the ledge"));
    }

    @GameTest(maxTicks = 200)
    public void puddleFindsHoleWithinFlowDistance(GameTestHelper helper) {
        // the hole is 3 blocks away, within the default water flow distance of 4, see ShortFlowDistanceTests
        FlowLayouts.puddleNearHole(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 1);

        helper.succeedWhen(() -> assertEquals(helper, 1, amountAt(helper, 4, 1, 1, Fluids.WATER), "water in the hole"));
    }

    @GameTest(maxTicks = 400)
    public void lavaSpreadsWithoutGainingOrLosing(GameTestHelper helper) {
        basin(helper, 3, 3, 2);
        setFluid(helper, 2, 1, 2, Fluids.LAVA, 8);
        assertConservedEveryTick(helper, Fluids.LAVA, 8);

        helper.runAfterDelay(300, () -> {
            assertTrue(helper, blocksHolding(helper, Fluids.LAVA) > 1, "lava should have spread out of its block");
            helper.succeed();
        });
    }
}
