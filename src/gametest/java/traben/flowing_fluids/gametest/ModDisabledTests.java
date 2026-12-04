package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * With enableMod off every fluid behaves as in vanilla: a source block spreads without running out, and flowing water
 * with no source dries up. See {@link WaterIgnoredTests} for the same with only water in the ignored fluids.
 */
public class ModDisabledTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:mod_disabled";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.enableMod = false;
    }

    /** A source in the middle of a 5x5 basin spreads over all of it, and is still a source. */
    static void assertSourceSpreadsLikeVanilla(GameTestHelper helper) {
        basin(helper, 5, 5, 2);
        setFluid(helper, 3, 1, 3, Fluids.WATER, 8);

        helper.succeedWhen(() -> {
            assertEquals(helper, 25, blocksHolding(helper, Fluids.WATER), "blocks holding water");
            assertEquals(helper, 8, amountAt(helper, 3, 1, 3, Fluids.WATER), "the source");
        });
    }

    /** Flowing water with no source dries up. */
    static void assertFlowingWaterDriesUpLikeVanilla(GameTestHelper helper) {
        basin(helper, 3, 3, 2);
        setFluid(helper, 2, 1, 2, Fluids.WATER, 4);

        helper.succeedWhen(() -> assertEquals(helper, 0, totalFluid(helper, Fluids.WATER), "water left"));
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void sourceSpreadsLikeVanilla(GameTestHelper helper) {
        assertSourceSpreadsLikeVanilla(helper);
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void flowingWaterDriesUpLikeVanilla(GameTestHelper helper) {
        assertFlowingWaterDriesUpLikeVanilla(helper);
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void lavaSourceSpreadsLikeVanilla(GameTestHelper helper) {
        basin(helper, 3, 3, 2);
        setFluid(helper, 2, 1, 2, Fluids.LAVA, 8);

        // vanilla overworld lava reaches 3 blocks, so all of a 3x3 basin
        helper.succeedWhen(() -> {
            assertEquals(helper, 9, blocksHolding(helper, Fluids.LAVA), "blocks holding lava");
            assertEquals(helper, 8, amountAt(helper, 2, 1, 2, Fluids.LAVA), "the source");
        });
    }
}
