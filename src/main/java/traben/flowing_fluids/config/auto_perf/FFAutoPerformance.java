package traben.flowing_fluids.config.auto_perf;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.config.FFConfig;
import traben.flowing_fluids.config.FFConfigPreset;

import java.util.ArrayList;
import java.util.Map;

/**
 * Automatic performance handling: every few seconds the server's tick time is compared to its target, see
 * MixinServer_AutoPerformance, and the fluid tick speed is moved between 10 levels ({@link PerformanceSpeed}, 0 is
 * the normal speed) to keep it below the target. Each auto performance mode has one preset per level, combining the
 * mode's {@link PerformanceQuality} with the level's speed.
 * <p>
 * The presets only change the in-memory config, never the saved file, so a restart begins at full speed again.
 */
@SuppressWarnings("unused")
public abstract class FFAutoPerformance {

    /** The presets of each mode, indexed by speed level. */
    private static final Map<FFConfig.AutoPerformance, FFConfigPreset[]> autoPerformanceMap = new Object2ObjectOpenHashMap<>();


    /** Records a tick time sample for the current level, for {@link #report()}. */
    public static void tickUnchanged(float mspt) {
        PerformanceMetric.metrics.get(currentAutoPerformanceLevel).tick(mspt);
    }

    private static int currentAutoPerformanceLevel = 0;

    public static int level() {
        return currentAutoPerformanceLevel;
    }

    /** Moves to a new speed level and records the tick time sample that caused it. The preset must be applied separately. */
    public static void setLevel(int level, float mspt) {
        currentAutoPerformanceLevel = level;
        tickUnchanged(mspt);
    }

    /** The preset for the configured mode at the current level. */
    public static FFConfigPreset current() {
        return getForModeAndLevel(FlowingFluids.config.autoPerformanceMode, currentAutoPerformanceLevel);
    }

    public static FFConfigPreset getForModeAndLevel(FFConfig.AutoPerformance mode, int level /* 0..PerformanceSpeed.max() */) {
        return autoPerformanceMap.get(mode)[level];
    }

    /** Returns to level 0 and applies its preset, if auto performance is enabled. */
    public static void resetAuto() {
        if (FlowingFluids.config.autoPerformanceMode.enabled()) {
            currentAutoPerformanceLevel = 0;
            getForModeAndLevel(FlowingFluids.config.autoPerformanceMode, 0).apply(FlowingFluids.config);
        }
    }

    /**
     * Creates the preset of every quality and speed combination. Each preset first resets the performance settings to
     * their defaults, then applies the speed's tick delays, then the quality's behaviour settings, so switching presets
     * never leaves settings from the previous one behind.
     */
    public static void registerPerformanceTypes() {
        for (PerformanceQuality quality : PerformanceQuality.values()) {
            var list = new ArrayList<FFConfigPreset>();
            for (PerformanceSpeed speed : PerformanceSpeed.values()) {
                list.add(new FFConfigPreset("Auto performance: quality " + quality + ", speed " + speed + "." + quality.explain() + speed.explain() +
                        "\nThis setting will only change some config settings and will leave the rest as is.",
                        "~auto_perf_" + quality.name().toLowerCase() + "_" + speed.name().toLowerCase()) {
                    @Override
                    public void apply(FFConfig config) {
                        resetPerformanceSettings(config);
                        speed.apply(config);
                        quality.apply(config);
                    }
                });
            }
            autoPerformanceMap.put(quality.toConfigType(), list.toArray(new FFConfigPreset[0]));
        }
    }

    /** Resets every setting a speed or quality may change to its default, leaving all other settings as they are. */
    private static void resetPerformanceSettings(FFConfig config) {
        var newConfig = new FFConfig();
        config.waterTickDelay = newConfig.waterTickDelay;
        config.lavaNetherTickDelay = newConfig.lavaNetherTickDelay;
        config.lavaTickDelay = newConfig.lavaTickDelay;
        config.playerBlockDistanceForFlowing = newConfig.playerBlockDistanceForFlowing;
        config.waterFlowDistance = newConfig.waterFlowDistance;
        config.lavaFlowDistance = newConfig.lavaFlowDistance;
        config.lavaNetherFlowDistance = newConfig.lavaNetherFlowDistance;
        config.randomTickLevelingDistance = newConfig.randomTickLevelingDistance;
        config.displacementDepthMultiplier = newConfig.displacementDepthMultiplier;
        config.tickDelaySpread = newConfig.tickDelaySpread;
    }

    /** Logs the average tick time and the number of adjustment intervals spent at each speed level. */
    public static void report() {
        var str = "\n-----------------------"
                + "\n Auto Performance Report: Mode (" + FlowingFluids.config.autoPerformanceMode + ")"
                + "\n-----------------------";

        float total = 0;
        int count = 0;
        for (PerformanceMetric metric : PerformanceMetric.metrics.values()) {
            float average = metric.averageMspt();
            total += average;
            if (average > 0f) count++;

            str +=    "\n Level " + metric.level + (metric.level == currentAutoPerformanceLevel ? " (current)" : "")
                    + "\n - Average mspt: " + average
                    + "\n - Intervals: " + metric.intervalsAtLevel
                    + "\n-----------------------";
        }
        str += "\n Overall average mspt across all levels: " + (count == 0 ? 0f : total / count);

        FlowingFluids.info(str + "\n-----------------------");
    }
}

