package traben.flowing_fluids.config;

import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.config.auto_perf.FFAutoPerformance;

import java.util.ArrayList;
import java.util.List;

/**
 * A named set of setting changes that can be applied with one command, see {@code /flowing_fluids
 * performance_and_presets presets}. Every preset registers itself on construction; the built in gameplay presets are
 * created in the static block below, along with the auto performance presets, whose command names start with
 * {@code ~}.
 */
@SuppressWarnings("unused")
public abstract class FFConfigPreset {

    static final String XPLN_AFFECTS_ALL = "\nThis setting will affect all config settings.";
    static final String XPLN_AFFECTS_SOME = "\nThis setting will only change some config settings and will leave the rest as is.";

    public static final List<FFConfigPreset> registered = new ArrayList<>();

    static {
        FFAutoPerformance.registerPerformanceTypes();

        new FFConfigPreset("The default configuration for Flowing Fluids.\nThis is equivalent to resetting the config.\nThis can also be considered the highest quality setting with no slowed down settings for performance." +
                        XPLN_AFFECTS_ALL, "default") {
            @Override
            public void apply(FFConfig config) {
                FlowingFluids.config = new FFConfig();
                // as reset_all_to_defaults does, restart auto performance, which is on by default, from its first level
                FFAutoPerformance.resetAuto();
            }
        };
        new FFConfigPreset("The No Infinite Biomes configuration for Flowing Fluids.\nThis will disable all infinite water settings for biomes such as oceans, rivers and swamps.\nBut this will keep rain refilling settings." +
                        XPLN_AFFECTS_SOME, "infinite_biomes_off") {
            @Override
            public void apply(FFConfig config) {
                config.oceanRiverSwampRefillChance = 0f;
                config.infiniteWaterBiomeNonConsumeChance = 0f;
                config.infiniteWaterBiomeDrainSurfaceChance = 0f;
                config.fastBiomeRefillAtSeaLevelOnly = false;
                FlowingFluids.config = config;
            }
        };
        new FFConfigPreset("The Infinite Biomes configuration for Flowing Fluids.\nThis will re-enable all infinite water settings for biomes such as oceans, rivers and swamps." +
                        XPLN_AFFECTS_SOME, "infinite_biomes_on") {
            @Override
            public void apply(FFConfig config) {
                var newConfig = new FFConfig();
                config.oceanRiverSwampRefillChance = newConfig.oceanRiverSwampRefillChance;
                config.infiniteWaterBiomeNonConsumeChance = newConfig.infiniteWaterBiomeNonConsumeChance;
                config.infiniteWaterBiomeDrainSurfaceChance = newConfig.infiniteWaterBiomeDrainSurfaceChance;
                config.fastBiomeRefillAtSeaLevelOnly = newConfig.fastBiomeRefillAtSeaLevelOnly;
                FlowingFluids.config = config;
            }
        };
        new FFConfigPreset("The Rain Can Flood configuration for Flowing Fluids.\nThis will enable rain to fill water blocks higher than just source blocks, allowing rain to be capable of flooding areas." +
                        XPLN_AFFECTS_SOME, "rain_can_flood") {
            @Override
            public void apply(FFConfig config) {
                config.rainFillsWaterHigherV2 = true;
                FlowingFluids.config = config;
            }
        };
        new FFConfigPreset("The No Gameplay Consumers configuration for Flowing Fluids.\nThis will disable all gameplay water consumption mechanics such as farmland drying, animals drinking to breed, and concrete drying." +
                        XPLN_AFFECTS_SOME, "gameplay_consumers_off") {
            @Override
            public void apply(FFConfig config) {
                config.farmlandDrainWaterChance = 0f;
                config.drinkWaterToBreedAnimalChance = 0f;
                config.concreteDrainsWaterChance = 0f;
                FlowingFluids.config = config;
            }
        };
        new FFConfigPreset("The Gameplay Consumers configuration for Flowing Fluids.\nThis will enable all gameplay water consumption mechanics such as farmland drying, animals drinking to breed, and concrete drying." +
                        XPLN_AFFECTS_SOME, "gameplay_consumers_on") {
            @Override
            public void apply(FFConfig config) {
                var newConfig = new FFConfig();
                config.farmlandDrainWaterChance = newConfig.farmlandDrainWaterChance;
                config.drinkWaterToBreedAnimalChance = newConfig.drinkWaterToBreedAnimalChance;
                config.concreteDrainsWaterChance = newConfig.concreteDrainsWaterChance;
                FlowingFluids.config = config;
            }
        };
        new FFConfigPreset("The No River Currents configuration for Flowing Fluids.\nThis will disable all river current behaviours by turning off the river_currents setting: the server will stop all river calculations and syncing, rivers will no longer show a flowing texture or push entities, and Create water wheels can no longer be driven by rivers.\nThe river texture and pushing settings are kept as they are, for when river currents are enabled again." +
                        XPLN_AFFECTS_SOME, "river_currents_off") {
            @Override
            public void apply(FFConfig config) {
                config.riverFlowEnabled = false;
                FlowingFluids.config = config;
            }
        };
        new FFConfigPreset("The River Currents configuration for Flowing Fluids.\nThis will enable all river current behaviours: the river_currents setting, the flowing texture on river water, and rivers pushing entities.\nCreate water wheels can then be driven by rivers, depending on the water wheel mode." +
                        XPLN_AFFECTS_SOME, "river_currents_on") {
            @Override
            public void apply(FFConfig config) {
                config.riverFlowEnabled = true;
                config.riverFlowVisuals = true;
                config.riverFlowPushesEntities = true;
                FlowingFluids.config = config;
            }
        };
    }

    /** What the preset changes, shown by its {@code explain} command and when it is applied. */
    public final String explanation;
    /** The preset's command name, also used in auto performance log messages. */
    public final String commandName;

    protected FFConfigPreset(String explanation, String commandName) {
        this.explanation = explanation;
        this.commandName = commandName;
        registered.add(this);
    }

    /**
     * Applies the preset's changes to the config and makes it the active config. The {@code default} preset replaces the
     * active config with a new one instead of changing the given one, and restarts auto performance from its first level.
     */
    public abstract void apply(FFConfig config);
}