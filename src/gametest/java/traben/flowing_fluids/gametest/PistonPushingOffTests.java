package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * With enablePistonPushing off, pistons destroy fluid in their way as in vanilla, even with displacement on.
 * The same layouts as in {@link PistonTests}.
 */
public class PistonPushingOffTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:piston_pushing_off";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.enablePistonPushing = false;
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void pistonHeadDestroysWater(GameTestHelper helper) {
        PistonTests.pistonHeadIntoFluid(helper, Fluids.WATER);

        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.PISTON_HEAD, 2, 1, 1);
            assertEquals(helper, 0, totalFluid(helper, Fluids.WATER), "water left");
        });
    }
}
