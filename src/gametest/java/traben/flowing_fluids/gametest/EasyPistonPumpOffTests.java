package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import traben.flowing_fluids.config.FFConfig;

/**
 * {@link EasyPistonPumpTests} with easyPistonPump off: the water falls back as soon as the piston has retracted.
 */
public class EasyPistonPumpOffTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:easy_piston_pump_off";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.easyPistonPump = false;
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void pushedWaterFallsBackStraightAway(GameTestHelper helper) {
        EasyPistonPumpTests.pulsePumpShaft(helper, 0, waited -> EasyPistonPumpTests.assertDidNotWait(helper, waited));
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void pushedWaterColumnFallsBackStraightAway(GameTestHelper helper) {
        EasyPistonPumpTests.pulsePumpShaft(helper, 2, waited -> EasyPistonPumpTests.assertDidNotWait(helper, waited));
    }
}
