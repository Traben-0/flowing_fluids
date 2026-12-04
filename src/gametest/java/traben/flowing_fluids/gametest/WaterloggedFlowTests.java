package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.material.Fluids;

/**
 * Water flowing into, out of and through waterloggable blocks, which hold 1-8 water like fluid blocks, with the default
 * waterlogged flow mode IN_AND_OUT. Water still can't pass a full face of the block, e.g. the back of stairs.
 * See {@link WaterloggedOnlyInTests} and {@link WaterloggedOnlyOutTests} for the other modes.
 */
public class WaterloggedFlowTests extends FFGameTest {

    @GameTest(maxTicks = 200)
    public void waterFlowsIntoWaterloggables(GameTestHelper helper) {
        FlowLayouts.waterNextToEmptySlab(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.succeedWhen(() -> assertTrue(helper, FlowLayouts.slabWater(helper) > 0, "the slab should have taken in water"));
    }

    @GameTest(maxTicks = 200)
    public void waterFlowsOutOfWaterloggables(GameTestHelper helper) {
        FlowLayouts.fullSlabNextToEmptyChannel(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.succeedWhen(() -> assertTrue(helper, FlowLayouts.slabWater(helper) < 8, "the slab should have let water out"));
    }

    @GameTest(maxTicks = 200)
    public void waterFlowsThroughFences(GameTestHelper helper) {
        // a fence in the middle of a channel, with all the water on one side of it
        basin(helper, 5, 1, 2);
        fill(helper, 3, 1, 1, 3, 1, 1, Blocks.OAK_FENCE.defaultBlockState());
        fillFluid(helper, 1, 1, 1, 2, 1, 1, Fluids.WATER, 8);
        assertConservedEveryTick(helper, Fluids.WATER, 16);

        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.OAK_FENCE, 3, 1, 1);
            assertTrue(helper, Site.of(helper).totalFluid(4, 1, 1, 5, 1, 1, Fluids.WATER) > 0,
                    "water should have reached the far side of the fence");
        });
    }

    @GameTest(maxTicks = 100)
    public void waterFillsSlabsFromAbove(GameTestHelper helper) {
        // a bottom slab is open on top
        basin(helper, 1, 1, 3);
        fill(helper, 1, 1, 1, 1, 1, 1, Blocks.OAK_SLAB.defaultBlockState());
        setFluid(helper, 1, 2, 1, Fluids.WATER, 8);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.OAK_SLAB, 1, 1, 1);
            assertEquals(helper, 8, amountAt(helper, 1, 1, 1, Fluids.WATER), "water in the slab");
        });
    }

    @GameTest(maxTicks = 200)
    public void waterEntersTheOpenFrontOfStairs(GameTestHelper helper) {
        // stairs facing west have their full back face to the west, the front to the east is half open
        stairsChannel(helper);
        setFluid(helper, 3, 1, 1, Fluids.WATER, 8);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.succeedWhen(() -> assertTrue(helper, amountAt(helper, 2, 1, 1, Fluids.WATER) > 0,
                "water should have entered the stairs from the front"));
    }

    @GameTest(maxTicks = 200)
    public void waterCannotPassTheBackOfStairs(GameTestHelper helper) {
        stairsChannel(helper);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 8);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.runAfterDelay(150, () -> {
            assertEquals(helper, 8, amountAt(helper, 1, 1, 1, Fluids.WATER), "water behind the stairs");
            assertEquals(helper, 0, amountAt(helper, 2, 1, 1, Fluids.WATER), "water in the stairs");
            helper.succeed();
        });
    }

    /** A 1 wide channel from x=1 to 3, with stairs facing west at x=2. */
    private static void stairsChannel(GameTestHelper helper) {
        basin(helper, 3, 1, 2);
        fill(helper, 2, 1, 1, 2, 1, 1,
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
    }
}
