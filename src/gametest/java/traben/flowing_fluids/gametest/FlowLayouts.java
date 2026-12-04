package traben.flowing_fluids.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Layouts used by flow tests under more than one config, so each comparison runs on exactly the same setup.
 */
final class FlowLayouts {

    private FlowLayouts() {}

    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** Height of the upper basin's water in {@link #basinWithHole}. */
    static final int UPPER_Y = 5;
    /** Water in {@link #basinWithHole}: 9 blocks of 2. */
    static final int BASIN_WITH_HOLE_WATER = 18;

    /**
     * A 3x3 basin holding 2 water per block at y=5, with a hole in the middle of its floor into a sealed, empty
     * 3x3x3 chamber below, which can hold all of it.
     */
    static void basinWithHole(GameTestHelper helper) {
        // the chamber, inside 1..3 on each axis
        FFGameTest.fill(helper, 0, 0, 0, 4, 4, 4, STONE);
        FFGameTest.fill(helper, 1, 1, 1, 3, 3, 3, AIR);
        // the basin on top, inside 1..3 at y=5 and 6
        FFGameTest.fill(helper, 0, 5, 0, 4, 6, 4, STONE);
        FFGameTest.fill(helper, 1, 5, 1, 3, 6, 3, AIR);
        // the hole
        FFGameTest.fill(helper, 2, 4, 2, 2, 4, 2, AIR);

        FFGameTest.fillFluid(helper, 1, UPPER_Y, 1, 3, UPPER_Y, 3, Fluids.WATER, 2);
    }

    /** @return the water left in the upper basin of {@link #basinWithHole} */
    static int upperBasinWater(GameTestHelper helper) {
        return Site.of(helper).totalFluid(1, UPPER_Y, 1, 3, UPPER_Y, 3, Fluids.WATER);
    }

    /** Where the puddle starts in {@link #puddleNearLedge} and {@link #puddleNearHole}. */
    static final int PUDDLE_X = 1, PUDDLE_Y = 2, PUDDLE_Z = 1;

    /**
     * A single block puddle of 1 water, the least water can be, on a 2 block long step in a 1 wide channel.
     * The step ends at the ledge, dropping 1 block to the channel floor: the puddle is 2 blocks from the edge.
     */
    static void puddleNearLedge(GameTestHelper helper) {
        puddleNearLedge(helper, Fluids.WATER, 1);
    }

    /** {@link #puddleNearLedge(GameTestHelper)} with any fluid and amount. */
    static void puddleNearLedge(GameTestHelper helper, Fluid fluid, int amount) {
        FFGameTest.basin(helper, 5, 1, 3);
        FFGameTest.fill(helper, 1, 1, 1, 2, 1, 1, STONE);
        FFGameTest.setFluid(helper, PUDDLE_X, PUDDLE_Y, PUDDLE_Z, fluid, amount);
    }

    /**
     * A single block puddle of 1 water on a raised floor in a 1 wide channel, with a hole in the floor 3 blocks away.
     */
    static void puddleNearHole(GameTestHelper helper) {
        puddleNearHole(helper, Fluids.WATER, 1);
    }

    /** {@link #puddleNearHole(GameTestHelper)} with any fluid and amount. */
    static void puddleNearHole(GameTestHelper helper, Fluid fluid, int amount) {
        FFGameTest.basin(helper, 6, 1, 3);
        FFGameTest.fill(helper, 1, 1, 1, 6, 1, 1, STONE);
        FFGameTest.fill(helper, 4, 1, 1, 4, 1, 1, AIR); // the hole
        FFGameTest.setFluid(helper, PUDDLE_X, PUDDLE_Y, PUDDLE_Z, fluid, amount);
    }

    /** @return the water at the starting position of the puddle */
    static int puddleStart(GameTestHelper helper) {
        return puddleStart(helper, Fluids.WATER);
    }

    /** @return the fluid at the starting position of the puddle */
    static int puddleStart(GameTestHelper helper, Fluid fluid) {
        return FFGameTest.amountAt(helper, PUDDLE_X, PUDDLE_Y, PUDDLE_Z, fluid);
    }

    /** Where the slab is in {@link #waterNextToEmptySlab} and {@link #fullSlabNextToEmptyChannel}. */
    static final int SLAB_X = 1, SLAB_Y = 1, SLAB_Z = 1;

    /** A 1 wide channel: a dry bottom slab at x=1, then 8 water at x=2, and empty space at x=3. */
    static void waterNextToEmptySlab(GameTestHelper helper) {
        FFGameTest.basin(helper, 3, 1, 2);
        FFGameTest.fill(helper, SLAB_X, SLAB_Y, SLAB_Z, SLAB_X, SLAB_Y, SLAB_Z, Blocks.OAK_SLAB.defaultBlockState());
        FFGameTest.setFluid(helper, 2, 1, 1, Fluids.WATER, 8);
    }

    /**
     * A 1 wide channel: a bottom slab holding 8 water at x=1, then empty space at x=2 and 3.
     * The channel is opened by removing a block next to the slab, as placing the slab alone doesn't tick its water,
     * like a player opening up a waterlogged block.
     */
    static void fullSlabNextToEmptyChannel(GameTestHelper helper) {
        FFGameTest.basin(helper, 3, 1, 2);
        FFGameTest.fill(helper, 2, 1, 1, 2, 1, 1, STONE);
        FFGameTest.fill(helper, SLAB_X, SLAB_Y, SLAB_Z, SLAB_X, SLAB_Y, SLAB_Z,
                traben.flowing_fluids.FFWaterlogging.withAmount(Blocks.OAK_SLAB.defaultBlockState(), 8));
        FFGameTest.fill(helper, 2, 1, 1, 2, 1, 1, AIR);
    }

    /** @return the water held by the slab, failing the test if it is no longer there */
    static int slabWater(GameTestHelper helper) {
        helper.assertBlockPresent(Blocks.OAK_SLAB, SLAB_X, SLAB_Y, SLAB_Z);
        return FFGameTest.amountAt(helper, SLAB_X, SLAB_Y, SLAB_Z, Fluids.WATER);
    }
}
