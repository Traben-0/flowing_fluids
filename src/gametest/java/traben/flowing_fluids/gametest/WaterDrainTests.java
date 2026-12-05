package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.block.Blocks;
//#if MC >= 26.1
//$$ import net.minecraft.world.level.block.FarmlandBlock;
//#else
import net.minecraft.world.level.block.FarmBlock;
//#endif
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

import java.util.List;

/**
 * Things that use up nearby water: farmland staying moist (MixinFarmBlock), concrete powder setting (MixinConcretePowderBlock)
 * and animals breeding (MixinEntityBreeding), each with its chance 1.
 * <p>
 * Each of these searches for water some blocks around it (4 for farmland, 8 for animals), so the tests keep them near the
 * middle of the test structure, out of reach of the water of other tests.
 */
public class WaterDrainTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:water_drains";

    //#if MC >= 26.1
    //$$ static final net.minecraft.world.level.block.state.properties.IntegerProperty MOISTURE = FarmlandBlock.MOISTURE;
    //#else
    static final net.minecraft.world.level.block.state.properties.IntegerProperty MOISTURE = FarmBlock.MOISTURE;
    //#endif

    //#if MC >= 26.2
    //$$ static final net.minecraft.world.level.block.Block CONCRETE_POWDER = Blocks.CONCRETE_POWDER.white();
    //$$ static final net.minecraft.world.level.block.Block CONCRETE = Blocks.CONCRETE.white();
    //$$ static final EntityType<Cow> COW = net.minecraft.world.entity.EntityTypes.COW;
    //#else
    static final net.minecraft.world.level.block.Block CONCRETE_POWDER = Blocks.WHITE_CONCRETE_POWDER;
    static final net.minecraft.world.level.block.Block CONCRETE = Blocks.WHITE_CONCRETE;
    static final EntityType<Cow> COW = EntityType.COW;
    //#endif

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.farmlandDrainWaterChance = 1;
        config.concreteDrainsWaterChance = 1;
        config.drinkWaterToBreedAnimalChance = 1;
    }

    @GameTest(environment = ENVIRONMENT)
    public void farmlandDrinksNearbyWater(GameTestHelper helper) {
        // farmland next to a sealed 1x1 hole of water
        fill(helper, 2, 0, 2, 5, 1, 4, Blocks.STONE.defaultBlockState());
        helper.setBlock(3, 1, 3, Blocks.FARMLAND.defaultBlockState().setValue(MOISTURE, 0));
        helper.setBlock(4, 1, 3, Blocks.AIR);
        setFluid(helper, 4, 1, 3, Fluids.WATER, 4);

        helper.randomTick(new BlockPos(3, 1, 3));

        assertEquals(helper, 7, helper.getBlockState(new BlockPos(3, 1, 3)).getValue(MOISTURE), "farmland moisture");
        assertEquals(helper, 3, amountAt(helper, 4, 1, 3, Fluids.WATER), "water left");
        helper.succeed();
    }

    @GameTest(environment = ENVIRONMENT)
    public void concretePowderUsesTheWaterThatSetsIt(GameTestHelper helper) {
        // powder next to a sealed 1x1 hole, then water is poured in
        fill(helper, 2, 0, 2, 5, 2, 4, Blocks.STONE.defaultBlockState());
        helper.setBlock(3, 1, 3, CONCRETE_POWDER);
        helper.setBlock(4, 1, 3, Blocks.AIR);
        helper.setBlock(4, 2, 3, Blocks.AIR);

        setFluid(helper, 4, 1, 3, Fluids.WATER, 4);

        helper.assertBlockPresent(CONCRETE, 3, 1, 3);
        assertEquals(helper, 3, amountAt(helper, 4, 1, 3, Fluids.WATER), "water left");
        helper.succeed();
    }

    //region animals

    /**
     * Builds a 2x1 pen at x 3-4, z 3, walled in 2 high, with a sealed 1x1 hole at 3,1,5 holding {@code water} (0 for
     * stone), then puts two cows in it ready to breed.
     */
    static void cowPen(GameTestHelper helper, int water) {
        fill(helper, 0, 0, 0, 7, 0, 7, Blocks.STONE.defaultBlockState());
        fill(helper, 2, 1, 2, 5, 2, 6, Blocks.STONE.defaultBlockState());
        fill(helper, 3, 1, 3, 4, 2, 3, Blocks.AIR.defaultBlockState());
        if (water > 0) {
            helper.setBlock(3, 1, 5, Blocks.AIR);
            setFluid(helper, 3, 1, 5, Fluids.WATER, water);
        }
        for (int x = 3; x <= 4; x++) {
            Cow cow = helper.spawn(COW, x, 1, 3);
            cow.setInLove(null);
        }
    }

    static List<Cow> calves(GameTestHelper helper) {
        return entities(helper, COW).stream().filter(Cow::isBaby).toList();
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 300)
    public void animalsDrinkNearbyWaterToBreed(GameTestHelper helper) {
        cowPen(helper, 4);

        helper.succeedWhen(() -> {
            assertEquals(helper, 1, calves(helper).size(), "calves born");
            assertEquals(helper, 3, amountAt(helper, 3, 1, 5, Fluids.WATER), "water left after the cows drank");
        });
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 300)
    public void animalsWithoutWaterDoNotBreed(GameTestHelper helper) {
        cowPen(helper, 0);

        // breeding without water sends both cows back to cooldown, as if they had bred, but without a calf
        helper.succeedWhen(() -> {
            assertEquals(helper, 0, calves(helper).size(), "calves born without water");
            List<Cow> cows = entities(helper, COW);
            assertTrue(helper, cows.stream().allMatch(cow -> !cow.isInLove() && cow.getAge() > 0),
                    "the cows should have tried to breed and been sent back to cooldown");
        });
    }

    //endregion
}
