package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * With water in the ignored fluids (fluidBlacklist) water behaves as in vanilla, as in {@link ModDisabledTests},
 * while lava is still finite.
 */
public class WaterIgnoredTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:water_ignored";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        // as the ignored_fluids add command does
        config.fluidBlacklist.add("minecraft:water");
        config.fluidBlacklist.add("minecraft:flowing_water");
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void sourceSpreadsLikeVanilla(GameTestHelper helper) {
        ModDisabledTests.assertSourceSpreadsLikeVanilla(helper);
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void flowingWaterDriesUpLikeVanilla(GameTestHelper helper) {
        ModDisabledTests.assertFlowingWaterDriesUpLikeVanilla(helper);
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 400)
    public void lavaIsStillFinite(GameTestHelper helper) {
        basin(helper, 3, 3, 2);
        setFluid(helper, 2, 1, 2, Fluids.LAVA, 8);
        assertConservedEveryTick(helper, Fluids.LAVA, 8);

        helper.runAfterDelay(300, () -> {
            assertTrue(helper, blocksHolding(helper, Fluids.LAVA) > 1, "lava should have spread out of its block");
            helper.succeed();
        });
    }
}
