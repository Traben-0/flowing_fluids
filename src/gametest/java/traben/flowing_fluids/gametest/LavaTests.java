package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.FlowingFluids;

/**
 * Lava in the overworld: slower than water (ticks every 15), it settles at 2 rather than 1 (its drop-off), and only looks
 * 2 blocks for an edge (lavaFlowDistance). Also its reactions with water, each of which uses up the drop off of the fluid that is used, 1 for water, 2 for lava.
 * See also FlowTests#lavaSpreadsWithoutGainingOrLosing.
 */
public class LavaTests extends FFGameTest {

    //region flowing

    @GameTest(maxTicks = 300)
    public void lavaFallsToTheBottomOfTheShaft(GameTestHelper helper) {
        // a sealed 1x1 shaft from y=1 to y=5
        fill(helper, 0, 0, 0, 2, 6, 2, Blocks.STONE.defaultBlockState());
        fill(helper, 1, 1, 1, 1, 5, 1, Blocks.AIR.defaultBlockState());
        setFluid(helper, 1, 5, 1, Fluids.LAVA, 8);
        assertConservedEveryTick(helper, Fluids.LAVA, 8);

        helper.succeedWhen(() -> assertEquals(helper, 8, amountAt(helper, 1, 1, 1, Fluids.LAVA), "lava at the bottom of the shaft"));
    }

    @GameTest(maxTicks = 300)
    public void shallowLavaStaysOnFlatGround(GameTestHelper helper) {
        // 2 is lava's drop-off, the least it spreads out to, where 2 water would spread to 1 and 1
        basin(helper, 3, 3, 2);
        setFluid(helper, 2, 1, 2, Fluids.LAVA, 2);
        assertConservedEveryTick(helper, Fluids.LAVA, 2);

        helper.runAfterDelay(250, () -> {
            assertEquals(helper, 2, amountAt(helper, 2, 1, 2, Fluids.LAVA), "lava where it started");
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 300)
    public void shallowWaterSpreadsWhereLavaWouldNot(GameTestHelper helper) {
        // the water counterpart of the test above
        basin(helper, 3, 3, 2);
        setFluid(helper, 2, 1, 2, Fluids.WATER, 2);
        assertConservedEveryTick(helper, Fluids.WATER, 2);

        helper.succeedWhen(() -> assertEquals(helper, 2, blocksHolding(helper, Fluids.WATER), "blocks holding the water"));
    }

    @GameTest(maxTicks = 400)
    public void shallowLavaFlowsOffTheLedge(GameTestHelper helper) {
        // the ledge is 2 blocks away, within the default lava flow distance of 2
        FlowLayouts.puddleNearLedge(helper, Fluids.LAVA, 2);
        assertConservedEveryTick(helper, Fluids.LAVA, 2);

        helper.succeedWhen(() -> assertEquals(helper, 2, Site.of(helper).totalFluid(1, 1, 1, 5, 1, 1, Fluids.LAVA),
                "lava on the channel floor below the ledge"));
    }

    @GameTest(maxTicks = 400)
    public void shallowLavaIgnoresHoleBeyondFlowDistance(GameTestHelper helper) {
        // the hole is 3 blocks away, where water would find it, see FlowTests#puddleFindsHoleWithinFlowDistance
        FlowLayouts.puddleNearHole(helper, Fluids.LAVA, 2);
        assertConservedEveryTick(helper, Fluids.LAVA, 2);

        helper.runAfterDelay(350, () -> {
            assertEquals(helper, 2, FlowLayouts.puddleStart(helper, Fluids.LAVA), "lava where it started");
            helper.succeed();
        });
    }

    //endregion

    //region reacting with water

    @GameTest
    public void lavaSourceNextToWaterBecomesObsidian(GameTestHelper helper) {
        basin(helper, 2, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 4);

        setFluid(helper, 2, 1, 1, Fluids.LAVA, 8);

        helper.assertBlockPresent(Blocks.OBSIDIAN, 2, 1, 1);
        assertEquals(helper, 3, amountAt(helper, 1, 1, 1, Fluids.WATER), "water used by the reaction");
        helper.succeed();
    }

    @GameTest
    public void waterArrivingNextToLavaSourceMakesObsidian(GameTestHelper helper) {
        // the lava reacts when its neighbour changes, rather than when it is placed as above
        basin(helper, 2, 1, 2);
        setFluid(helper, 2, 1, 1, Fluids.LAVA, 8);

        setFluid(helper, 1, 1, 1, Fluids.WATER, 4);

        helper.assertBlockPresent(Blocks.OBSIDIAN, 2, 1, 1);
        assertEquals(helper, 3, amountAt(helper, 1, 1, 1, Fluids.WATER), "water used by the reaction");
        helper.succeed();
    }

    @GameTest
    public void deepLavaNextToWaterBecomesObsidian(GameTestHelper helper) {
        // 6 is the default minLavaLevelForObsidian, vanilla needs a source
        basin(helper, 2, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 4);

        setFluid(helper, 2, 1, 1, Fluids.LAVA, 6);

        helper.assertBlockPresent(Blocks.OBSIDIAN, 2, 1, 1);
        assertEquals(helper, 3, amountAt(helper, 1, 1, 1, Fluids.WATER), "water used by the reaction");
        helper.succeed();
    }

    @GameTest
    public void shallowLavaNextToWaterBecomesCobblestone(GameTestHelper helper) {
        basin(helper, 2, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 4);

        setFluid(helper, 2, 1, 1, Fluids.LAVA, 5);

        helper.assertBlockPresent(Blocks.COBBLESTONE, 2, 1, 1);
        assertEquals(helper, 3, amountAt(helper, 1, 1, 1, Fluids.WATER), "water used by the reaction");
        helper.succeed();
    }

    @GameTest
    public void loweredObsidianLevelTurnsShallowerLavaToObsidian(GameTestHelper helper) {
        basin(helper, 2, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 4);

        FlowingFluids.config.minLavaLevelForObsidian = 3;
        try {
            setFluid(helper, 2, 1, 1, Fluids.LAVA, 5);
        } finally {
            FlowingFluids.config.minLavaLevelForObsidian = 6;
        }

        helper.assertBlockPresent(Blocks.OBSIDIAN, 2, 1, 1);
        helper.succeed();
    }

    /**
     * Places lava above the water once the chunk runs scheduled ticks: the lava only flows onto the water on its own
     * tick, so a chunk slow to start ticking after the structure is placed could otherwise use up the test's time.
     */
    static void placeLavaOnceTicking(GameTestHelper helper, int amount) {
        boolean[] placed = {false};
        helper.onEachTick(() -> {
            if (!placed[0] && runsScheduledTicks(helper, new BlockPos(1, 2, 1))) {
                placed[0] = true;
                setFluid(helper, 1, 2, 1, Fluids.LAVA, amount);
            }
        });
    }

    @GameTest(maxTicks = 100)
    public void lavaFlowingOntoWaterMakesStone(GameTestHelper helper) {
        basin(helper, 1, 1, 3);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 8);
        placeLavaOnceTicking(helper, 8);

        // the reaction uses up lava's drop off, 2, the water block below becomes the stone
        helper.succeedWhen(() -> {
            assertStonePresent(helper, 1, 1, 1);
            assertEquals(helper, 6, amountAt(helper, 1, 2, 1, Fluids.LAVA), "lava left above the stone");
        });
    }

    @GameTest(maxTicks = 100)
    public void lavaThinnerThanItsDropOffFlowingOntoWaterMakesStone(GameTestHelper helper) {
        basin(helper, 1, 1, 3);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 8);
        placeLavaOnceTicking(helper, 1);

        // only 1 lava to use up
        helper.succeedWhen(() -> {
            assertStonePresent(helper, 1, 1, 1);
            assertEquals(helper, 0, amountAt(helper, 1, 2, 1, Fluids.LAVA), "lava left above the stone");
        });
    }

    /**
     * Asserts the stone lava makes on water is at the relative position. TerraFirmaCraft swaps it for the hardened form
     * of the rock around it, through the loader's fluid placing a block event, so with it any hardened rock counts.
     */
    private static void assertStonePresent(GameTestHelper helper, int x, int y, int z) {
        //#if TFC
        //$$ var block = helper.getBlockState(new BlockPos(x, y, z)).getBlock();
        //$$ var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
        //$$ if (FlowingFluids.TERRAFIRMACRAFT && id.getNamespace().equals("tfc") && id.getPath().startsWith("rock/hardened/")) return;
        //#endif
        helper.assertBlockPresent(Blocks.STONE, x, y, z);
    }

    //endregion
}
