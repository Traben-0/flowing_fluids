package traben.flowing_fluids.gametest;

import it.unimi.dsi.fastutil.Pair;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.FFFluidUtils;

/**
 * The connected fluid searches that move fluid around in bulk: collecting fluid for buckets, pumps and flowing, and
 * placing fluid into a connected body, e.g. for displacement and rain.
 * <p>
 * These call the searches directly and assert straight away within the same tick, before any fluid ticks can run,
 * so the results are exact.
 */
public class ConnectedSearchTests extends FFGameTest {

    @GameTest
    public void collectTakesExactlyMaxFromConnectedPool(GameTestHelper helper) {
        basin(helper, 3, 3, 2);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 4); // 9 blocks of 4 = 36

        int collected = FFFluidUtils.collectConnectedFluidAmountAndRemove(
                helper.getLevel(), abs(helper, 2, 1, 2), 1, 10, Fluids.WATER);

        assertEquals(helper, 10, collected, "collected amount");
        assertEquals(helper, 26, totalFluid(helper, Fluids.WATER), "water left in the basin");
        helper.succeed();
    }

    @GameTest
    public void collectFromSingleBlockLeavesTheRest(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 8);

        int collected = FFFluidUtils.collectConnectedFluidAmountAndRemove(
                helper.getLevel(), abs(helper, 1, 1, 1), 1, 5, Fluids.WATER);

        assertEquals(helper, 5, collected, "collected amount");
        assertEquals(helper, 3, amountAt(helper, 1, 1, 1, Fluids.WATER), "water left in the block");
        helper.succeed();
    }

    @GameTest
    public void collectTakesNothingWhenMinimumNotMet(GameTestHelper helper) {
        basin(helper, 3, 1, 2);
        fillFluid(helper, 1, 1, 1, 3, 1, 1, Fluids.WATER, 2); // 3 blocks of 2 = 6

        var result = FFFluidUtils.collectConnectedFluidAmountAndRemoveAction(
                helper.getLevel(), abs(helper, 1, 1, 1), 8, 8, Fluids.WATER);

        assertEquals(helper, 0, result.first(), "collected amount");
        assertTrue(helper, result.second() == null, "no removal action should be given when the minimum is not met");
        assertEquals(helper, 6, totalFluid(helper, Fluids.WATER), "water left in the basin");
        helper.succeed();
    }

    @GameTest
    public void collectActionChangesNothingUntilRun(GameTestHelper helper) {
        basin(helper, 3, 3, 2);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 4);

        var result = FFFluidUtils.collectConnectedFluidAmountAndRemoveAction(
                helper.getLevel(), abs(helper, 2, 1, 2), 1, 20, Fluids.WATER);

        assertEquals(helper, 20, result.first(), "amount found");
        assertEquals(helper, 36, totalFluid(helper, Fluids.WATER), "water before running the action");
        result.second().run();
        assertEquals(helper, 16, totalFluid(helper, Fluids.WATER), "water after running the action");
        helper.succeed();
    }

    @GameTest
    public void collectDoesNotCrossWalls(GameTestHelper helper) {
        // two pools of 6 blocks either side of a stone wall at x=3
        basin(helper, 5, 3, 2);
        fill(helper, 3, 1, 1, 3, 2, 3, Blocks.STONE.defaultBlockState());
        fillFluid(helper, 1, 1, 1, 2, 1, 3, Fluids.WATER, 8);
        fillFluid(helper, 4, 1, 1, 5, 1, 3, Fluids.WATER, 8);

        int collected = FFFluidUtils.collectConnectedFluidAmountAndRemove(
                helper.getLevel(), abs(helper, 1, 1, 1), 1, 100, Fluids.WATER);

        assertEquals(helper, 48, collected, "collected amount, all of the first pool");
        int rightPool = 0;
        for (int x = 4; x <= 5; x++) {
            for (int z = 1; z <= 3; z++) {
                rightPool += amountAt(helper, x, 1, z, Fluids.WATER);
            }
        }
        assertEquals(helper, 48, rightPool, "water in the pool behind the wall");
        helper.succeed();
    }

    @GameTest
    public void placeFillsTheStartBlockFirst(GameTestHelper helper) {
        basin(helper, 3, 3, 2);
        setFluid(helper, 2, 1, 2, Fluids.WATER, 6);

        int remainder = FFFluidUtils.addAmountToFluidAtPosWithRemainderAndTrySpreadIfFull(
                helper.getLevel(), abs(helper, 2, 1, 2), Fluids.WATER, 10);

        assertEquals(helper, 0, remainder, "amount left unplaced");
        assertEquals(helper, 8, amountAt(helper, 2, 1, 2, Fluids.WATER), "start block");
        assertEquals(helper, 16, totalFluid(helper, Fluids.WATER), "water in the basin");
        helper.succeed();
    }

    @GameTest
    public void placeSpreadsAcrossConnectedSpace(GameTestHelper helper) {
        basin(helper, 3, 3, 2);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 7); // 9 blocks with 1 space each

        int remainder = FFFluidUtils.addAmountToFluidAtPosWithRemainderAndTrySpreadIfFull(
                helper.getLevel(), abs(helper, 2, 1, 2), Fluids.WATER, 9);

        assertEquals(helper, 0, remainder, "amount left unplaced");
        // where it lands isn't asserted, the search can reach the open space above before the far side of the basin
        assertEquals(helper, 72, totalFluid(helper, Fluids.WATER), "water in the basin");
        helper.succeed();
    }

    @GameTest
    public void placeGivesEverythingBackWhenEnclosed(GameTestHelper helper) {
        // a single full block of water, sealed in stone on all sides
        fill(helper, 0, 0, 0, 2, 2, 2, Blocks.STONE.defaultBlockState());
        setFluid(helper, 1, 1, 1, Fluids.WATER, 8);

        Pair<Integer, Runnable> result = FFFluidUtils.placeConnectedFluidAmountAndPlaceAction(
                helper.getLevel(), abs(helper, 1, 1, 1), 4, Fluids.WATER);

        assertEquals(helper, 4, result.first(), "amount left unplaced");
        assertTrue(helper, result.second() == null, "no placement action should be given when nothing fits");
        assertEquals(helper, 8, totalFluid(helper, Fluids.WATER), "water in the enclosure");
        helper.succeed();
    }

    @GameTest
    public void placeReturnsTheRemainderWhenPartlyFull(GameTestHelper helper) {
        // a sealed 2 block chamber with 3 space in total
        fill(helper, 0, 0, 0, 3, 2, 2, Blocks.STONE.defaultBlockState());
        setFluid(helper, 1, 1, 1, Fluids.WATER, 7);
        setFluid(helper, 2, 1, 1, Fluids.WATER, 6);

        int remainder = FFFluidUtils.addAmountToFluidAtPosWithRemainderAndTrySpreadIfFull(
                helper.getLevel(), abs(helper, 1, 1, 1), Fluids.WATER, 5);

        assertEquals(helper, 2, remainder, "amount left unplaced");
        assertEquals(helper, 16, totalFluid(helper, Fluids.WATER), "water in the chamber");
        helper.succeed();
    }

    @GameTest
    public void collectThenPlaceKeepsTheTotal(GameTestHelper helper) {
        basin(helper, 4, 4, 2);
        fillFluid(helper, 1, 1, 1, 4, 1, 4, Fluids.WATER, 3); // 16 blocks of 3 = 48

        int collected = FFFluidUtils.collectConnectedFluidAmountAndRemove(
                helper.getLevel(), abs(helper, 1, 1, 1), 20, 20, Fluids.WATER);
        assertEquals(helper, 20, collected, "collected amount");
        assertEquals(helper, 28, totalFluid(helper, Fluids.WATER), "water after collecting");

        // place it back somewhere that still holds water, as placement must start from the same fluid
        int x = -1, z = -1;
        for (int i = 1; i <= 4 && x < 0; i++) {
            for (int j = 1; j <= 4; j++) {
                if (amountAt(helper, i, 1, j, Fluids.WATER) > 0) {
                    x = i;
                    z = j;
                    break;
                }
            }
        }
        assertTrue(helper, x > 0, "some water should be left to place into");
        int remainder = FFFluidUtils.addAmountToFluidAtPosWithRemainderAndTrySpreadIfFull(
                helper.getLevel(), abs(helper, x, 1, z), Fluids.WATER, collected);

        assertEquals(helper, 0, remainder, "amount left unplaced");
        assertEquals(helper, 48, totalFluid(helper, Fluids.WATER), "water after placing it back");
        helper.succeed();
    }
}
