package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * Cauldrons and glass bottles, which must not make water from nothing, see MixinCauldronInteraction and MixinBottleItem.
 * <p>
 * A cauldron's 3 levels hold 2, 5 and 8 water, so partial buckets fill it as far as they can and keep the rest.
 * A glass bottle takes 3 water from the connected water, and needs at least 2.
 */
public class CauldronAndBottleTests extends FFGameTest {

    static final BlockPos CAULDRON = new BlockPos(1, 1, 1);

    static void cauldron(GameTestHelper helper, int level) {
        fill(helper, 0, 0, 0, 2, 0, 2, Blocks.STONE.defaultBlockState());
        helper.setBlock(CAULDRON, level == 0
                ? Blocks.CAULDRON.defaultBlockState()
                : Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, level));
    }

    /** @return the cauldron's water level, 0 when empty */
    static int cauldronLevel(GameTestHelper helper) {
        BlockState state = helper.getBlockState(CAULDRON);
        if (state.is(Blocks.CAULDRON)) return 0;
        assertTrue(helper, state.is(Blocks.WATER_CAULDRON), "expected a cauldron of water but was " + state);
        return state.getValue(LayeredCauldronBlock.LEVEL);
    }

    /** Uses the stack on the cauldron. @return the stack held afterwards */
    static ItemStack useOnCauldron(GameTestHelper helper, ItemStack stack) {
        ItemStack[] held = new ItemStack[1];
        asPlayerLookingDown(helper, 1, 3, 1, player -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            helper.useBlock(CAULDRON, player);
            held[0] = player.getMainHandItem();
        });
        return held[0];
    }

    //region cauldrons

    @GameTest
    public void partialBucketFillsCauldronAsFarAsItCan(GameTestHelper helper) {
        cauldron(helper, 0);

        ItemStack held = useOnCauldron(helper, bucketOf(Fluids.WATER, 5));

        assertEquals(helper, 2, cauldronLevel(helper), "cauldron level, which holds 5 water");
        assertEquals(helper, 0, bucketAmount(helper, held, Fluids.WATER), "water left in the bucket");
        helper.succeed();
    }

    @GameTest
    public void smallBucketKeepsWhatTheCauldronCannotTake(GameTestHelper helper) {
        cauldron(helper, 0);

        ItemStack held = useOnCauldron(helper, bucketOf(Fluids.WATER, 3));

        assertEquals(helper, 1, cauldronLevel(helper), "cauldron level, which holds 2 water");
        assertEquals(helper, 1, bucketAmount(helper, held, Fluids.WATER), "water left in the bucket");
        helper.succeed();
    }

    @GameTest
    public void emptyBucketTakesWhatTheCauldronHolds(GameTestHelper helper) {
        cauldron(helper, 2);

        ItemStack held = useOnCauldron(helper, new ItemStack(Items.BUCKET));

        assertEquals(helper, 0, cauldronLevel(helper), "cauldron level");
        assertEquals(helper, 5, bucketAmount(helper, held, Fluids.WATER), "water in the bucket, from a level 2 cauldron");
        helper.succeed();
    }

    @GameTest
    public void partialLavaBucketCannotFillCauldron(GameTestHelper helper) {
        cauldron(helper, 0);

        ItemStack held = useOnCauldron(helper, bucketOf(Fluids.LAVA, 5));

        helper.assertBlockPresent(Blocks.CAULDRON, CAULDRON);
        assertEquals(helper, 5, bucketAmount(helper, held, Fluids.LAVA), "lava left in the bucket");
        helper.succeed();
    }

    //endregion

    //region bottles

    @GameTest
    public void bottleTakesWaterFromPartialWater(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 4);

        asPlayerLookingDown(helper, 1, 4, 1, player -> {
            ItemStack held = useItem(player, new ItemStack(Items.GLASS_BOTTLE));
            assertTrue(helper, held.is(Items.POTION), "the bottle should be filled, but is " + held);
        });

        assertEquals(helper, 1, amountAt(helper, 1, 1, 1, Fluids.WATER), "water left, a bottle takes 3");
        helper.succeed();
    }

    @GameTest
    public void bottleNeedsMoreThanAPuddle(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 1);

        asPlayerLookingDown(helper, 1, 4, 1, player -> {
            ItemStack held = useItem(player, new ItemStack(Items.GLASS_BOTTLE));
            assertTrue(helper, held.is(Items.GLASS_BOTTLE), "the bottle should still be empty, but is " + held);
        });

        assertEquals(helper, 1, amountAt(helper, 1, 1, 1, Fluids.WATER), "water left");
        helper.succeed();
    }

    //endregion
}
