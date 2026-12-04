package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FFWaterlogging;

/**
 * Leveled waterlogging, where waterloggable blocks hold 1-8 water like a fluid block, see {@link FFWaterlogging}.
 */
public class WaterloggingTests extends FFGameTest {

    @GameTest
    public void waterloggableBlocksGetTheLevelProperty(GameTestHelper helper) {
        BlockState slab = Blocks.OAK_SLAB.defaultBlockState();
        assertTrue(helper, FFWaterlogging.isLeveled(slab), "slabs should support leveled waterlogging");
        assertTrue(helper, !FFWaterlogging.isLegacyWaterloggable(slab), "slabs should not be legacy waterloggable");
        assertTrue(helper, !FFWaterlogging.isLeveled(Blocks.STONE.defaultBlockState()), "stone is not waterloggable");
        helper.succeed();
    }

    @GameTest
    public void amountRoundTripsThroughTheBlockState(GameTestHelper helper) {
        BlockState slab = Blocks.OAK_SLAB.defaultBlockState();
        for (int amount = 0; amount <= 8; amount++) {
            BlockState state = FFWaterlogging.withAmount(slab, amount);
            assertEquals(helper, amount, FFWaterlogging.getAmount(state), "amount stored");
            assertEquals(helper, amount, state.getFluidState().getAmount(), "fluid state amount");
        }
        // dry states keep the full level, so vanilla's setValue(WATERLOGGED, true) still means full
        assertEquals(helper, FFWaterlogging.FULL, FFWaterlogging.withAmount(slab, 0).getValue(FFWaterlogging.WATERLOG_LEVEL),
                "level of a dry state");
        helper.succeed();
    }

    @GameTest
    public void vanillaWaterloggingMeansFull(GameTestHelper helper) {
        BlockState state = Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        assertEquals(helper, 8, state.getFluidState().getAmount(), "fluid amount of a vanilla waterlogged slab");
        helper.succeed();
    }

    @GameTest
    public void settingAnAmountKeepsTheBlock(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        helper.setBlock(1, 1, 1, Blocks.OAK_SLAB);

        boolean set = FFFluidUtils.setFluidStateAtPosToNewAmount(helper.getLevel(), abs(helper, 1, 1, 1), Fluids.WATER, 5);

        assertTrue(helper, set, "setting the amount should succeed");
        helper.assertBlockPresent(Blocks.OAK_SLAB, 1, 1, 1);
        assertEquals(helper, 5, amountAt(helper, 1, 1, 1, Fluids.WATER), "water in the slab");
        helper.succeed();
    }

    @GameTest
    public void placingASlabIntoPartialWaterWaterlogsIt(GameTestHelper helper) {
        // vanilla only waterlogs a placed block in source water, see MixinBlockItem
        basin(helper, 1, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 4);

        asPlayerLookingDown(helper, 1, 4, 1, player -> useItemOnTopOf(helper, player, new ItemStack(Items.OAK_SLAB), 1, 0, 1));

        helper.assertBlockPresent(Blocks.OAK_SLAB, 1, 1, 1);
        assertEquals(helper, 4, amountAt(helper, 1, 1, 1, Fluids.WATER), "water in the slab");
        assertEquals(helper, 4, totalFluid(helper, Fluids.WATER), "water in all");
        helper.succeed();
    }

    @GameTest
    public void collectingFromWaterloggedBlockLeavesTheRest(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        helper.setBlock(1, 1, 1, FFWaterlogging.withAmount(Blocks.OAK_SLAB.defaultBlockState(), 6));

        int collected = FFFluidUtils.collectConnectedFluidAmountAndRemove(
                helper.getLevel(), abs(helper, 1, 1, 1), 1, 2, Fluids.WATER);

        assertEquals(helper, 2, collected, "collected amount");
        helper.assertBlockPresent(Blocks.OAK_SLAB, 1, 1, 1);
        assertEquals(helper, 4, amountAt(helper, 1, 1, 1, Fluids.WATER), "water left in the slab");
        helper.succeed();
    }

    @GameTest
    public void drainingWaterloggedBlockKeepsTheBlock(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        helper.setBlock(1, 1, 1, FFWaterlogging.withAmount(Blocks.OAK_SLAB.defaultBlockState(), 3));

        int collected = FFFluidUtils.collectConnectedFluidAmountAndRemove(
                helper.getLevel(), abs(helper, 1, 1, 1), 1, 8, Fluids.WATER);

        assertEquals(helper, 3, collected, "collected amount");
        helper.assertBlockPresent(Blocks.OAK_SLAB, 1, 1, 1);
        assertEquals(helper, 0, amountAt(helper, 1, 1, 1, Fluids.WATER), "water left in the slab");
        helper.succeed();
    }
}
