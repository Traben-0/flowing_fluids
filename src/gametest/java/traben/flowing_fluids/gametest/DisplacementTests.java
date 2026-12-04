package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.FlowingFluids;

/**
 * Placing a block where fluid is pushes that fluid out of the way rather than deleting it, see
 * {@link traben.flowing_fluids.FFFluidUtils#displaceFluids}. Displacement runs within the block placement,
 * so these assert straight away, before any fluid ticks.
 */
public class DisplacementTests extends FFGameTest {

    @GameTest
    public void placedBlockDisplacesWater(GameTestHelper helper) {
        basin(helper, 3, 3, 3);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 4); // 9 blocks of 4 = 36

        helper.setBlock(2, 1, 2, Blocks.STONE);

        helper.assertBlockPresent(Blocks.STONE, 2, 1, 2);
        assertEquals(helper, 36, totalFluid(helper, Fluids.WATER), "water after placing a block into it");
        helper.succeed();
    }

    @GameTest
    public void placedBlockDisplacesUpFirst(GameTestHelper helper) {
        basin(helper, 3, 3, 3);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 4);

        helper.setBlock(2, 1, 2, Blocks.STONE);

        assertEquals(helper, 4, amountAt(helper, 2, 2, 2, Fluids.WATER), "water moved up above the placed block");
        helper.succeed();
    }

    @GameTest
    public void placedBlockDisplacesLava(GameTestHelper helper) {
        basin(helper, 3, 3, 3);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.LAVA, 8); // 72

        helper.setBlock(2, 1, 2, Blocks.STONE);

        assertEquals(helper, 72, totalFluid(helper, Fluids.LAVA), "lava after placing a block into it");
        helper.succeed();
    }

    @GameTest
    public void displacementPushesSidewaysWhenCovered(GameTestHelper helper) {
        // a covered 3x1 channel, so displaced water can only go sideways
        fill(helper, 0, 0, 0, 4, 2, 2, Blocks.STONE.defaultBlockState());
        fill(helper, 1, 1, 1, 3, 1, 1, Blocks.AIR.defaultBlockState());
        setFluid(helper, 1, 1, 1, Fluids.WATER, 2);
        setFluid(helper, 2, 1, 1, Fluids.WATER, 5);
        setFluid(helper, 3, 1, 1, Fluids.WATER, 2);

        helper.setBlock(2, 1, 1, Blocks.STONE);

        assertEquals(helper, 9, totalFluid(helper, Fluids.WATER), "water after placing a block into it");
        helper.succeed();
    }

    @GameTest
    public void disabledDisplacementDeletesTheFluid(GameTestHelper helper) {
        basin(helper, 3, 3, 3);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 4);

        FlowingFluids.config.enableDisplacement = false;
        try {
            helper.setBlock(2, 1, 2, Blocks.STONE);
        } finally {
            FlowingFluids.config.enableDisplacement = true;
        }

        assertEquals(helper, 32, totalFluid(helper, Fluids.WATER), "water after placing a block into it");
        helper.succeed();
    }

    /**
     * Builds a sealed 5x5x1 tank of full water, roofed, with only its far corner at 5,1,5 empty, 192 water in all.
     * Placing a block at the near corner 1,1,1 leaves 8 water that can only go to the far corner, which the displacement
     * search reaches only after every other block of the tank.
     */
    static void tankWithFarSpace(GameTestHelper helper) {
        fill(helper, 0, 0, 0, 6, 2, 6, Blocks.STONE.defaultBlockState());
        fillFluid(helper, 1, 1, 1, 5, 1, 5, Fluids.WATER, 8);
        fill(helper, 5, 1, 5, 5, 1, 5, Blocks.AIR.defaultBlockState());
    }

    @GameTest
    public void displacementSearchesAcrossTheWholeTank(GameTestHelper helper) {
        tankWithFarSpace(helper);

        helper.setBlock(1, 1, 1, Blocks.STONE);

        assertEquals(helper, 192, totalFluid(helper, Fluids.WATER), "water after placing a block into the tank");
        assertEquals(helper, 8, amountAt(helper, 5, 1, 5, Fluids.WATER), "water pushed into the far corner");
        helper.succeed();
    }

    @GameTest
    public void smallDisplacementDepthMultiplierLimitsTheSearch(GameTestHelper helper) {
        // 0.1 searches 20 blocks, fewer than the tank has before its far corner
        tankWithFarSpace(helper);

        FlowingFluids.config.displacementDepthMultiplier = 0.1f;
        try {
            helper.setBlock(1, 1, 1, Blocks.STONE);
        } finally {
            FlowingFluids.config.displacementDepthMultiplier = 1;
        }

        assertEquals(helper, 184, totalFluid(helper, Fluids.WATER), "water after placing a block into the tank, the displaced 8 is lost");
        helper.succeed();
    }

    @GameTest
    public void placingABlockItemIntoWaterDisplacesIt(GameTestHelper helper) {
        // as a player places it, see WaterloggingTests#placingASlabIntoPartialWaterWaterlogsIt for waterloggable blocks
        basin(helper, 3, 3, 3);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 4); // 36

        asPlayerLookingDown(helper, 2, 4, 2, player -> useItemOnTopOf(helper, player, new ItemStack(Items.STONE), 2, 0, 2));

        helper.assertBlockPresent(Blocks.STONE, 2, 1, 2);
        assertEquals(helper, 36, totalFluid(helper, Fluids.WATER), "water after placing a block into it");
        helper.succeed();
    }

    @GameTest
    public void nonDisplacerBlockReplacesSourceWater(GameTestHelper helper) {
        basin(helper, 3, 3, 3);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 8);

        helper.setBlock(2, 1, 2, Blocks.PACKED_ICE);

        assertEquals(helper, 64, totalFluid(helper, Fluids.WATER), "water after placing ice into it");
        helper.succeed();
    }

    @GameTest
    public void nonDisplacerBlockReplacesTheFluid(GameTestHelper helper) {
        // ice is in the default non displacers for water, so it takes the water's place without moving it
        basin(helper, 3, 3, 3);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 4);

        helper.setBlock(2, 1, 2, Blocks.PACKED_ICE);

        assertEquals(helper, 32, totalFluid(helper, Fluids.WATER), "water after placing ice into it");
        helper.succeed();
    }
}
