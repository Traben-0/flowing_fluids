package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.material.Fluids;

/**
 * Buckets hold 1-8 of a fluid, shown as the item's damage, see MixinBucketItem, MixinLiquidBlock#ff$modifyBucket and
 * MixinDispenserBlock. An empty bucket takes up to 8 from the connected fluid, a partial bucket places what it holds.
 * <p>
 * Players use the bucket from 3 blocks above the target, looking straight down, see {@link #asPlayerLookingDown}.
 * Dispensers face down into a sealed 1x1 hole, see {@link #dispenserOverHole}.
 */
public class BucketTests extends FFGameTest {

    //region players

    @GameTest
    public void emptyBucketTakesPartialWater(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 3);

        asPlayerLookingDown(helper, 1, 4, 1, player -> {
            ItemStack held = useItem(player, new ItemStack(Items.BUCKET));
            assertEquals(helper, 3, bucketAmount(helper, held, Fluids.WATER), "water in the bucket");
        });

        assertEquals(helper, 0, totalFluid(helper, Fluids.WATER), "water left");
        helper.succeed();
    }

    @GameTest
    public void emptyBucketTakesAFullBucketFromConnectedWater(GameTestHelper helper) {
        basin(helper, 2, 2, 2);
        fillFluid(helper, 1, 1, 1, 2, 1, 2, Fluids.WATER, 4); // 16

        asPlayerLookingDown(helper, 1, 4, 1, player -> {
            ItemStack held = useItem(player, new ItemStack(Items.BUCKET));
            assertEquals(helper, 8, bucketAmount(helper, held, Fluids.WATER), "water in the bucket");
            assertEquals(helper, 0, held.getDamageValue(), "damage of a full bucket, so it stacks with vanilla buckets");
        });

        assertEquals(helper, 8, totalFluid(helper, Fluids.WATER), "water left");
        helper.succeed();
    }

    @GameTest
    public void partialBucketPlacesWhatItHolds(GameTestHelper helper) {
        basin(helper, 1, 1, 2);

        asPlayerLookingDown(helper, 1, 4, 1, player -> {
            ItemStack held = useItem(player, bucketOf(Fluids.WATER, 5));
            assertTrue(helper, held.is(Items.BUCKET), "the bucket should be empty, but is " + held);
        });

        assertEquals(helper, 5, amountAt(helper, 1, 1, 1, Fluids.WATER), "water placed");
        helper.succeed();
    }

    @GameTest
    public void partialBucketTopsUpPartialWater(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 2);

        asPlayerLookingDown(helper, 1, 4, 1, player -> {
            ItemStack held = useItem(player, bucketOf(Fluids.WATER, 5));
            assertTrue(helper, held.is(Items.BUCKET), "the bucket should be empty, but is " + held);
        });

        assertEquals(helper, 7, amountAt(helper, 1, 1, 1, Fluids.WATER), "water after topping it up");
        helper.succeed();
    }

    @GameTest
    public void pouringMoreThanFitsKeepsTheTotal(GameTestHelper helper) {
        basin(helper, 2, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 6);

        asPlayerLookingDown(helper, 1, 4, 1, player -> {
            ItemStack held = useItem(player, bucketOf(Fluids.WATER, 5));
            int inBucket = bucketAmount(helper, held, Fluids.WATER);
            assertEquals(helper, 11, totalFluid(helper, Fluids.WATER) + inBucket, "water in the world and the bucket");
            assertTrue(helper, inBucket < 5, "some water should have been poured");
        });
        helper.succeed();
    }

    @GameTest
    public void takingAndPouringBackKeepsTheTotal(GameTestHelper helper) {
        basin(helper, 3, 3, 2);
        fillFluid(helper, 1, 1, 1, 3, 1, 3, Fluids.WATER, 3); // 27

        asPlayerLookingDown(helper, 2, 4, 2, player -> {
            ItemStack held = useItem(player, new ItemStack(Items.BUCKET));
            assertEquals(helper, 8, bucketAmount(helper, held, Fluids.WATER), "water in the bucket");
            assertEquals(helper, 19, totalFluid(helper, Fluids.WATER), "water left after taking a bucket");

            held = useItem(player, held);
            assertTrue(helper, held.is(Items.BUCKET), "the bucket should be empty, but is " + held);
        });

        assertEquals(helper, 27, totalFluid(helper, Fluids.WATER), "water after pouring it back");
        helper.succeed();
    }

    //endregion

    //region dispensers

    static final BlockPos DISPENSER = new BlockPos(1, 2, 1);

    /**
     * Builds a dispenser facing down into a sealed 1x1 hole at 1,1,1 holding {@code water} (0 for none), loads it with
     * the stack and powers it.
     */
    static void dispenserOverHole(GameTestHelper helper, int water, ItemStack stack) {
        fill(helper, 0, 0, 0, 2, 1, 2, Blocks.STONE.defaultBlockState());
        fill(helper, 1, 1, 1, 1, 1, 1, Blocks.AIR.defaultBlockState());
        if (water > 0) setFluid(helper, 1, 1, 1, Fluids.WATER, water);
        helper.setBlock(DISPENSER, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.DOWN));
        ((DispenserBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DISPENSER))).setItem(0, stack);
        helper.setBlock(0, 2, 1, Blocks.REDSTONE_BLOCK);
    }

    static ItemStack dispenserItem(GameTestHelper helper) {
        return ((DispenserBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DISPENSER))).getItem(0);
    }

    @GameTest(maxTicks = 40)
    public void dispenserFillsEmptyBucketFromPartialWater(GameTestHelper helper) {
        dispenserOverHole(helper, 3, new ItemStack(Items.BUCKET));

        helper.succeedWhen(() -> {
            assertEquals(helper, 0, amountAt(helper, 1, 1, 1, Fluids.WATER), "water left in the hole");
            assertEquals(helper, 3, bucketAmount(helper, dispenserItem(helper), Fluids.WATER), "water in the dispensed bucket");
        });
    }

    @GameTest(maxTicks = 40)
    public void dispenserEmptiesPartialBucket(GameTestHelper helper) {
        dispenserOverHole(helper, 0, bucketOf(Fluids.WATER, 5));

        helper.succeedWhen(() -> {
            assertEquals(helper, 5, amountAt(helper, 1, 1, 1, Fluids.WATER), "water placed in the hole");
            assertTrue(helper, dispenserItem(helper).is(Items.BUCKET), "the bucket should be empty, but is " + dispenserItem(helper));
        });
    }

    @GameTest(maxTicks = 40)
    public void dispenserTopsUpPartialWater(GameTestHelper helper) {
        dispenserOverHole(helper, 2, bucketOf(Fluids.WATER, 5));

        helper.succeedWhen(() -> {
            assertEquals(helper, 7, amountAt(helper, 1, 1, 1, Fluids.WATER), "water in the hole");
            assertTrue(helper, dispenserItem(helper).is(Items.BUCKET), "the bucket should be empty, but is " + dispenserItem(helper));
        });
    }

    //endregion
}
