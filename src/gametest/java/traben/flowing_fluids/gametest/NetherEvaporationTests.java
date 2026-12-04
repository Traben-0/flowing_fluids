package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.biome.Biomes;
import traben.flowing_fluids.config.FFConfig;

/**
 * Water in nether biomes evaporates 3 at a time, whatever its depth, see MixinWaterFluid#ff$tryEvaporateNether, with
 * the nether evaporation chance 1 and random ticks called directly. Each test sets its site to a nether biome, so these
 * run in their own environment, see {@link Site#setBiome}.
 */
public class NetherEvaporationTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:nether_evaporation";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.evaporationNetherChance = 1;
    }

    static void netherBasin(GameTestHelper helper) {
        Site.of(helper).setBiome(Biomes.NETHER_WASTES);
        basin(helper, 1, 1, 2);
    }

    @GameTest(environment = ENVIRONMENT)
    public void waterEvaporatesInTheNether(GameTestHelper helper) {
        netherBasin(helper);
        assertEquals(helper, 2, EvaporationTests.randomTicked(helper, 1, 1, 1, 5), "water after a random tick");
        helper.succeed();
    }

    @GameTest(environment = ENVIRONMENT)
    public void puddleEvaporatesInTheNether(GameTestHelper helper) {
        netherBasin(helper);
        assertEquals(helper, 0, EvaporationTests.randomTicked(helper, 1, 1, 1, 1), "water after a random tick");
        helper.succeed();
    }
}
