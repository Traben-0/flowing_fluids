package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * Lone puddles of water evaporate, see MixinWaterFluid#ff$tryEvaporate, with the evaporation chance 1 and random ticks
 * called directly. Only water at its drop off (1) resting on something other than water evaporates.
 * See {@link NetherEvaporationTests} for nether biomes.
 */
public class EvaporationTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:evaporation";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.evaporationChanceV2 = 1;
    }

    /** Places the water and random ticks it. @return the water left */
    static int randomTicked(GameTestHelper helper, int x, int y, int z, int water) {
        Site site = Site.of(helper);
        site.setFluid(x, y, z, Fluids.WATER, water);
        InfiniteBiomeTests.randomTick(site, x, y, z);
        return site.amountAt(x, y, z, Fluids.WATER);
    }

    @GameTest(environment = ENVIRONMENT)
    public void puddleEvaporates(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        assertEquals(helper, 0, randomTicked(helper, 1, 1, 1, 1), "water after a random tick");
        helper.succeed();
    }

    @GameTest(environment = ENVIRONMENT)
    public void deeperWaterDoesNotEvaporate(GameTestHelper helper) {
        basin(helper, 1, 1, 2);
        assertEquals(helper, 2, randomTicked(helper, 1, 1, 1, 2), "water after a random tick");
        helper.succeed();
    }

    @GameTest(environment = ENVIRONMENT)
    public void puddleOnWaterDoesNotEvaporate(GameTestHelper helper) {
        basin(helper, 1, 1, 3);
        setFluid(helper, 1, 1, 1, Fluids.WATER, 8);
        assertEquals(helper, 1, randomTicked(helper, 1, 2, 1, 1), "water after a random tick");
        helper.succeed();
    }
}
