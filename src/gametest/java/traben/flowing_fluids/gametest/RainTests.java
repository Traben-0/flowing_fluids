package traben.flowing_fluids.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * Rain tops up water that is open to the sky, see MixinWaterFluid#ff$tryRainFill. It runs in rain, with the rain chance 1.
 * Rain only fills within a third of the evaporation chance, so that is set to 3 for the fill to be certain.
 * <p>
 * The tests build in the test structure, set to plains, below y=0 where infinite biome refilling never applies, so
 * neither the world's own biomes nor infinite biomes can change the outcome. Random ticks are called directly, as in
 * {@link InfiniteBiomeTests}, once the light engine has the sky light the test relies on.
 */
public class RainTests extends FFGameTest {

    static final String ENVIRONMENT = "flowing_fluids_gametest:rain";

    @Override
    protected String environment() {
        return ENVIRONMENT;
    }

    @Override
    protected void configure(FFConfig config) {
        config.rainRefillChance = 1;
        config.evaporationChanceV2 = 3;
    }

    static Site site(GameTestHelper helper) {
        Site site = Site.of(helper);
        site.setBiome(Biomes.PLAINS);
        return site;
    }

    /**
     * @return a sequence that waits until it is raining and the position has, or lacks, full sky light, as rain fills
     * only water that sees the sky. The rain fades in after the environment sets the weather, and isRaining() is false
     * until it is a fifth of the way in.
     */
    static GameTestSequence whenRaining(Site site, int x, int y, int z, boolean skyVisible) {
        return site.helper().startSequence().thenWaitUntil(() -> {
            assertTrue(site.helper(), site.level().isRaining(), "waiting for the rain to start");
            site.assertSkyLight(x, y, z, light -> skyVisible == (light == 15), skyVisible ? "15" : "below 15");
        });
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void rainTopsUpWaterOpenToTheSky(GameTestHelper helper) {
        Site site = site(helper);
        site.basin(1, 1, 2);

        whenRaining(site, 1, 2, 1, true).thenExecute(() -> {
            site.setFluid(1, 1, 1, Fluids.WATER, 4);
            InfiniteBiomeTests.randomTick(site, 1, 1, 1);
            assertEquals(helper, 5, site.amountAt(1, 1, 1, Fluids.WATER), "water after a random tick in the rain");
        }).thenSucceed();
    }

    @GameTest(environment = ENVIRONMENT, maxTicks = 200)
    public void rainDoesNotFillCoveredWater(GameTestHelper helper) {
        Site site = site(helper);
        site.basin(1, 1, 3);
        site.setBlock(1, 2, 1, Blocks.STONE.defaultBlockState()); // roof

        // until the light engine catches up the roof still reads as full sky light, as if it weren't there
        whenRaining(site, 1, 2, 1, false).thenExecute(() -> {
            site.setFluid(1, 1, 1, Fluids.WATER, 4);
            InfiniteBiomeTests.randomTick(site, 1, 1, 1);
            assertEquals(helper, 4, site.amountAt(1, 1, 1, Fluids.WATER), "water after a random tick in the rain");
        }).thenSucceed();
    }
}
