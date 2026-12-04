package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.FlowingFluids;

/**
 * Partial water freezes in cold biomes when it has at least minWaterLevelForIce (4), vanilla only freezes sources,
 * see MixinIceCreationCondition.
 * <p>
 * Freezing happens at random positions in the weather tick, so these ask a cold biome directly whether the water would
 * freeze. The biome's own temperature decides, so the biome of the test site doesn't matter.
 */
public class IceTests extends FFGameTest {

    static boolean wouldFreeze(GameTestHelper helper, int water) {
        basin(helper, 1, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, water);
        Biome cold = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.SNOWY_PLAINS).value();
        return cold.shouldFreeze(helper.getLevel(), abs(helper, 1, 1, 1), false);
    }

    @GameTest
    public void waterAtTheMinimumLevelFreezes(GameTestHelper helper) {
        assertTrue(helper, wouldFreeze(helper, 4), "4 water should freeze");
        helper.succeed();
    }

    @GameTest
    public void shallowerWaterDoesNotFreeze(GameTestHelper helper) {
        assertTrue(helper, !wouldFreeze(helper, 3), "3 water should not freeze");
        helper.succeed();
    }

    @GameTest
    public void loweredMinimumLetsShallowerWaterFreeze(GameTestHelper helper) {
        FlowingFluids.config.minWaterLevelForIce = 2;
        try {
            assertTrue(helper, wouldFreeze(helper, 3), "3 water should freeze with a minimum of 2");
        } finally {
            FlowingFluids.config.minWaterLevelForIce = 4;
        }
        helper.succeed();
    }
}
