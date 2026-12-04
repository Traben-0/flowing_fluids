package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

import static traben.flowing_fluids.gametest.InfiniteBiomeTests.*;

/**
 * The same setups as {@link InfiniteBiomeTests} in plains, which is not an infinite biome, so water behaves as normal.
 * <p>
 * These run in their own environment, as {@link Site#setBiome} also sets the biome around a site, which would reach the
 * neighbouring ocean sites if they ran in the same batch.
 */
public class OutsideInfiniteBiomeTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:outside_infinite_biomes";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        configureInfiniteBiomes(config);
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void flowingConsumesWater(GameTestHelper helper) {
        Site site = site(helper, Biomes.PLAINS);
        site.basin(3, 3, 2);

        whenLit(site, 2, 1, 2, true)
                .thenExecute(() -> site.setFluid(2, 1, 2, Fluids.WATER, 8))
                .thenExecuteFor(60, () -> assertEquals(helper, 8, site.totalFluid(Fluids.WATER), "total water at tick " + helper.getTick()))
                .thenExecute(() -> assertTrue(helper, site.blocksHolding(Fluids.WATER) > 1, "water should have spread out of its block"))
                .thenSucceed();
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 100)
    public void randomTickDoesNotRefill(GameTestHelper helper) {
        Site site = site(helper, Biomes.PLAINS);
        site.basin(1, 1, 2);

        whenLit(site, 1, 1, 1, true).thenExecute(() -> {
            site.setFluid(1, 1, 1, Fluids.WATER, 4);
            randomTick(site, 1, 1, 1);
            assertEquals(helper, 4, site.amountAt(1, 1, 1, Fluids.WATER), "water after a random tick " + describe(site, 1, 1, 1));
        }).thenSucceed();
    }
}
