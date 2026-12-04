package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Pistons pushing into fluid, which moves the fluid out of the way rather than destroying it, see
 * FFFluidUtils#displaceFluids. The fluid goes in the direction of the push first, then anywhere else it can, as for
 * other displacement.
 * <p>
 * Vanilla pistons clear a fluid in their way by setting it to air with flags 18, which is how the mod tells a piston
 * push from other block changes, and MixinPistonAirPlacementMarker records the push direction.
 * <p>
 * Each test powers its piston with a redstone block as it is built, the piston moves at the end of that tick, before
 * the fluid would flow.
 */
public class PistonTests extends FFGameTest {

    /** Where the piston is in {@link #pistonChannel}. */
    static final int PISTON_X = 1, PISTON_Y = 1, PISTON_Z = 1;

    /**
     * A 1 wide channel inside x=1..length along x, with a piston at x=1 pushing towards +x, unpowered.
     * {@link #power} it to push.
     */
    static void pistonChannel(GameTestHelper helper, int length) {
        basin(helper, length, 1, 2);
        fill(helper, PISTON_X, PISTON_Y, PISTON_Z, PISTON_X, PISTON_Y, PISTON_Z,
                Blocks.PISTON.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.EAST));
    }

    /** Powers the piston of {@link #pistonChannel} with a redstone block on top of it. */
    static void power(GameTestHelper helper) {
        fill(helper, PISTON_X, PISTON_Y + 1, PISTON_Z, PISTON_X, PISTON_Y + 1, PISTON_Z, Blocks.REDSTONE_BLOCK.defaultBlockState());
    }

    /** A piston head pushing straight into fluid, with empty channel ahead of it. */
    static void pistonHeadIntoFluid(GameTestHelper helper, Fluid fluid) {
        pistonChannel(helper, 5);
        setFluid(helper, 2, 1, 1, fluid, 8);
        power(helper);
    }

    @GameTest(maxTicks = 100)
    public void pistonHeadPushesWaterAhead(GameTestHelper helper) {
        pistonHeadIntoFluid(helper, Fluids.WATER);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.PISTON_HEAD, 2, 1, 1);
            assertEquals(helper, 8, Site.of(helper).totalFluid(3, 1, 1, 5, 1, 1, Fluids.WATER), "water ahead of the piston");
        });
    }

    @GameTest(maxTicks = 200)
    public void pistonHeadPushesLavaAhead(GameTestHelper helper) {
        pistonHeadIntoFluid(helper, Fluids.LAVA);
        assertConservedEveryTick(helper, Fluids.LAVA, 8);

        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.PISTON_HEAD, 2, 1, 1);
            assertEquals(helper, 8, Site.of(helper).totalFluid(3, 1, 1, 5, 1, 1, Fluids.LAVA), "lava ahead of the piston");
        });
    }

    @GameTest(maxTicks = 100)
    public void pistonPushesWaterInItsDirectionFirst(GameTestHelper helper) {
        // a stone block pushed into a level channel of 4 water per block, which is also open above
        pistonChannel(helper, 5);
        fill(helper, 2, 1, 1, 2, 1, 1, Blocks.STONE.defaultBlockState());
        fillFluid(helper, 3, 1, 1, 5, 1, 1, Fluids.WATER, 4);
        power(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 12);

        // where the pushed water went, on the tick of the push, before it flows on: other displacement would go up first
        int[][] holder = {null};
        helper.onEachTick(() -> {
            if (holder[0] == null && !helper.getBlockState(new BlockPos(3, 1, 1)).is(Blocks.WATER)) {
                holder[0] = new int[]{amountAt(helper, 4, 1, 1, Fluids.WATER), amountAt(helper, 3, 2, 1, Fluids.WATER)};
            }
        });

        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.STONE, 3, 1, 1);
            assertTrue(helper, holder[0] != null, "the push was not seen");
            assertEquals(helper, 8, holder[0][0], "water just ahead of the pushed block, on the tick of the push");
            assertEquals(helper, 0, holder[0][1], "water above the pushed block, on the tick of the push");
        });
    }

    @GameTest(maxTicks = 100)
    public void pistonPushedWaterGoesElsewhereWhenBlockedAhead(GameTestHelper helper) {
        // the water is against the end of the channel, so can only go up, over the pushed block
        pistonChannel(helper, 3);
        fill(helper, 2, 1, 1, 2, 1, 1, Blocks.STONE.defaultBlockState());
        setFluid(helper, 3, 1, 1, Fluids.WATER, 8);
        power(helper);
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.STONE, 3, 1, 1);
            assertEquals(helper, 8, Site.of(helper).totalFluid(1, 2, 1, 3, 2, 1, Fluids.WATER), "water on top of the channel");
        });
    }

    @GameTest(maxTicks = 100)
    public void pistonPushingUpLiftsWater(GameTestHelper helper) {
        // a sealed 1x1 shaft, a piston at the bottom pushing a stone block up into water
        fill(helper, 0, 0, 0, 2, 6, 2, Blocks.STONE.defaultBlockState());
        fill(helper, 1, 1, 1, 1, 6, 1, Blocks.AIR.defaultBlockState());
        fill(helper, 1, 1, 1, 1, 1, 1, Blocks.PISTON.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP));
        fill(helper, 1, 2, 1, 1, 2, 1, Blocks.STONE.defaultBlockState());
        setFluid(helper, 1, 3, 1, Fluids.WATER, 8);
        fill(helper, 0, 1, 1, 0, 1, 1, Blocks.REDSTONE_BLOCK.defaultBlockState());
        assertConservedEveryTick(helper, Fluids.WATER, 8);

        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.STONE, 1, 3, 1);
            assertEquals(helper, 8, amountAt(helper, 1, 4, 1, Fluids.WATER), "water lifted above the pushed block");
        });
    }
}
