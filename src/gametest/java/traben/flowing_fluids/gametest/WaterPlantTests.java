package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.material.Fluids;

/**
 * Water plants hold full water, so they only survive where that water could not flow out of them sideways, and kelp only
 * grows into full water, see MixinSeaGrassBlock, MixinKelpBlock and MixinKelpPlantBlock.
 */
public class WaterPlantTests extends FFGameTest {

    static boolean canSurvive(GameTestHelper helper, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        return helper.getBlockState(pos).canSurvive(helper.getLevel(), helper.absolutePos(pos));
    }

    @GameTest
    public void seagrassSurvivesWhereItsWaterCannotFlowAway(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        helper.setBlock(1, 1, 1, Blocks.SEAGRASS);

        assertTrue(helper, canSurvive(helper, 1, 1, 1), "seagrass in a 1x1 hole should survive");
        helper.succeed();
    }

    @GameTest
    public void seagrassSurvivesNextToFullWater(GameTestHelper helper) {
        basin(helper, 2, 1, 2);
        helper.setBlock(1, 1, 1, Blocks.SEAGRASS);
        setFluid(helper, 2, 1, 1, Fluids.WATER, 8);

        assertTrue(helper, canSurvive(helper, 1, 1, 1), "seagrass next to full water should survive");
        helper.succeed();
    }

    @GameTest
    public void seagrassBreaksWhenItsWaterCouldFlowAway(GameTestHelper helper) {
        basin(helper, 2, 1, 2);
        helper.setBlock(2, 1, 1, Blocks.STONE);
        helper.setBlock(1, 1, 1, Blocks.SEAGRASS);

        helper.setBlock(2, 1, 1, Blocks.AIR);

        helper.assertBlockNotPresent(Blocks.SEAGRASS, 1, 1, 1);
        helper.succeed();
    }

    /** Kelp at 1,1,1 in a 1x1 hole, with {@code waterAbove} water above it. @return whether bone meal would grow it */
    static boolean kelpCanGrow(GameTestHelper helper, int waterAbove) {
        basin(helper, 1, 1, 3);
        helper.setBlock(1, 1, 1, Blocks.KELP);
        setFluid(helper, 1, 2, 1, Fluids.WATER, waterAbove);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        //#if MC >= 26.3
        //$$ return ((KelpBlock) Blocks.KELP).isValidBonemealTarget(helper.getLevel(), pos, helper.getLevel().getBlockState(pos),
        //$$         net.minecraft.world.level.block.BonemealSource.INTERACTION);
        //#elseif MC > 12001
        return ((KelpBlock) Blocks.KELP).isValidBonemealTarget(helper.getLevel(), pos, helper.getLevel().getBlockState(pos));
        //#else
        //$$ return ((KelpBlock) Blocks.KELP).isValidBonemealTarget(helper.getLevel(), pos, helper.getLevel().getBlockState(pos), false);
        //#endif
    }

    @GameTest
    public void kelpGrowsIntoFullWater(GameTestHelper helper) {
        assertTrue(helper, kelpCanGrow(helper, 8), "kelp should be able to grow into full water");
        helper.succeed();
    }

    @GameTest
    public void kelpDoesNotGrowIntoPartialWater(GameTestHelper helper) {
        assertTrue(helper, !kelpCanGrow(helper, 5), "kelp should not grow into partial water");
        helper.succeed();
    }
}
