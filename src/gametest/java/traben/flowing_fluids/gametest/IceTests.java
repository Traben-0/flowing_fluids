package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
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
 * <p>
 * Partial water at the minimum freezes exactly when a full block of water would, which is checked against a full block
 * in the same place, as on Forge 1.20.1 TerraFirmaCraft decides how cold it is from its own climate instead.
 */
public class IceTests extends FFGameTest {

    static boolean wouldFreeze(GameTestHelper helper, int water) {
        basin(helper, 1, 1, 2);
        setFluid(helper, 1, 1, 1, Fluids.WATER, water);
        Biome cold = Site.biome(helper.getLevel(), Biomes.SNOWY_PLAINS).value();
        return cold.shouldFreeze(helper.getLevel(), abs(helper, 1, 1, 1), false);
    }

    /** @return whether a full block of water would freeze, which it should in the cold biome, unless its climate decides */
    static boolean fullBlockWouldFreeze(GameTestHelper helper) {
        boolean freezes = wouldFreeze(helper, 8);
        //#if TFC && FORGE
        //$$ // TerraFirmaCraft's climate decides instead of the biome's temperature, which may be warm in the test world
        //$$ if (FlowingFluids.TERRAFIRMACRAFT) return freezes;
        //#endif
        assertTrue(helper, freezes, "a full block of water should freeze");
        return true;
    }

    @GameTest
    public void waterAtTheMinimumLevelFreezes(GameTestHelper helper) {
        assertEquals(helper, fullBlockWouldFreeze(helper), wouldFreeze(helper, 4), "whether 4 water freezes, as a full block does");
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
            assertEquals(helper, fullBlockWouldFreeze(helper), wouldFreeze(helper, 3), "whether 3 water freezes with a minimum of 2, as a full block does");
        } finally {
            FlowingFluids.config.minWaterLevelForIce = 4;
        }
        helper.succeed();
    }
}
