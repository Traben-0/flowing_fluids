package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.material.Fluids;

/**
 * The easy piston pump: water above a retracting upward piston waits before flowing back down into the space the
 * piston head leaves, so a pulsing piston can keep pushing water up a shaft, see MixinFlowingFluid#checkAndFlowDown.
 * <p>
 * Each test is a sealed 1x1 shaft with a piston at the bottom facing up, under 8 water. The piston is pulsed once,
 * pushing the water up the shaft, then retracting, leaving an empty space the water can only fall back into.
 * The tests measure how long the water waits once the piston starts retracting.
 * See {@link EasyPistonPumpOffTests} for the same with the pump off.
 */
public class EasyPistonPumpTests extends FFGameTest {

    /** Ticks the piston is powered for, enough to fully extend. */
    static final int POWERED_TICKS = 5;
    /** The least the water must wait with the pump, the delay is 10 ticks. */
    static final int MIN_PUMP_WAIT = 8;
    /** The most the water may wait without the pump, as it falls once the piston has finished retracting. */
    static final int MAX_NO_PUMP_WAIT = 4;

    /**
     * Builds the shaft and pulses the piston.
     *
     * @param waterAbove blocks of full water already in the shaft above the water the piston pushes
     * @param check      checks the ticks from the start of the retraction to the water falling back, when it falls
     */
    static void pulsePumpShaft(GameTestHelper helper, int waterAbove, java.util.function.IntConsumer check) {
        int water = 1 + waterAbove;
        fill(helper, 0, 0, 0, 2, 7, 2, Blocks.STONE.defaultBlockState());
        fill(helper, 1, 1, 1, 1, 6, 1, Blocks.AIR.defaultBlockState());
        fill(helper, 1, 1, 1, 1, 1, 1, Blocks.PISTON.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP));
        fillFluid(helper, 1, 2, 1, 1, 1 + water, 1, Fluids.WATER, 8);
        assertConservedEveryTick(helper, Fluids.WATER, water * 8);

        // the tick the piston starts retracting, and the tick water is back in the space it left
        long[] retracting = {-1};
        boolean[] fell = {false};
        boolean[] pulsed = {false};
        boolean[] tickingWhenRetracting = {false};
        helper.onEachTick(() -> {
            if (!pulsed[0] && runsScheduledTicks(helper, new BlockPos(1, 2, 1))) {
                pulsed[0] = true;
                fill(helper, 0, 1, 1, 0, 1, 1, Blocks.REDSTONE_BLOCK.defaultBlockState());
                helper.runAfterDelay(POWERED_TICKS, () -> fill(helper, 0, 1, 1, 0, 1, 1, Blocks.STONE.defaultBlockState()));
            }
            if (retracting[0] < 0 && helper.getBlockState(new BlockPos(1, 1, 1)).is(Blocks.MOVING_PISTON)) {
                retracting[0] = helper.getTick();
                tickingWhenRetracting[0] = runsScheduledTicks(helper, new BlockPos(1, 2, 1));
            }
            if (retracting[0] >= 0 && !fell[0] && amountAt(helper, 1, 2, 1, Fluids.WATER) > 0) {
                fell[0] = true;
                // a failure says whether the chunk could run the water's tick then, as that would explain one
                assertTrue(helper, tickingWhenRetracting[0], "the chunk was not running scheduled ticks as the piston retracted");
                check.accept((int) (helper.getTick() - retracting[0]));
            }
        });

        helper.succeedWhen(() -> {
            assertTrue(helper, fell[0], "the water has not fallen back down yet");
            for (int y = 2; y <= 1 + water; y++) {
                assertEquals(helper, 8, amountAt(helper, 1, y, 1, Fluids.WATER), "water settled back at y=" + y);
            }
        });
    }

    static void assertWaitedForPump(GameTestHelper helper, int waited) {
        assertTrue(helper, waited >= MIN_PUMP_WAIT,
                "water fell back " + waited + " ticks after the piston started retracting, it should wait at least " + MIN_PUMP_WAIT);
    }

    static void assertDidNotWait(GameTestHelper helper, int waited) {
        assertTrue(helper, waited <= MAX_NO_PUMP_WAIT,
                "water fell back " + waited + " ticks after the piston started retracting, without the pump it should take at most " + MAX_NO_PUMP_WAIT);
    }

    @GameTest(maxTicks = 100)
    public void pushedWaterWaitsBeforeFallingBack(GameTestHelper helper) {
        pulsePumpShaft(helper, 0, waited -> assertWaitedForPump(helper, waited));
    }

    @GameTest(maxTicks = 100)
    public void pushedWaterColumnWaitsBeforeFallingBack(GameTestHelper helper) {
        pulsePumpShaft(helper, 2, waited -> assertWaitedForPump(helper, waited));
    }
}
