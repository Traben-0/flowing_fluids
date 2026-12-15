package traben.flowing_fluids;

import java.util.concurrent.atomic.LongAdder;

/**
 * Optional timing for the world gen fluid plugging, toggled by the "~debug world_gen_plug_timer" command.
 * World gen runs on several threads at once, so the counters are LongAdders and the times are summed CPU-side
 * time across all of them, not wall clock time.
 */
public final class PlugTimer {

    /** Whether timing is on, checked before any timing work so it costs nothing while off. */
    public static volatile boolean enabled = false;

    /** Chunks whose feature step finished while the timer was on. */
    public static final LongAdder chunks = new LongAdder();
    /** Time spent in the vanilla feature step, including the cost of recording writes for plugging. */
    public static final LongAdder featureNanos = new LongAdder();
    /** Time spent plugging, after the feature step. */
    public static final LongAdder plugNanos = new LongAdder();
    /** Blocks placed by plugging; also counts plugs from the surround debug command while the timer is on. */
    public static final LongAdder plugs = new LongAdder();
    /** Writes into neighbouring chunks that were recorded for checking. */
    public static final LongAdder recordedWrites = new LongAdder();

    private PlugTimer() {
    }

    /** Clears all counters. */
    public static void reset() {
        chunks.reset();
        featureNanos.reset();
        plugNanos.reset();
        plugs.reset();
        recordedWrites.reset();
    }

    /** The counters as a readable summary for chat, with per chunk averages. */
    public static String results() {
        long chunkCount = chunks.sum();
        if (chunkCount == 0) {
            return "No chunks have been generated while the timer was on. Generate some new chunks to get results.";
        }
        double featureMs = featureNanos.sum() / 1_000_000.0;
        double plugMs = plugNanos.sum() / 1_000_000.0;
        return String.format("""
                        Chunks generated: %d
                        Feature step total: %.1f ms (%.1f µs per chunk)
                        Plugging total: %.1f ms (%.1f µs per chunk)
                        Plugging time compared to the feature step: %.2f%%
                        Blocks placed by plugging: %d (%.2f per chunk)
                        Writes into neighbouring chunks checked: %d (%.1f per chunk)""",
                chunkCount,
                featureMs, featureMs * 1000 / chunkCount,
                plugMs, plugMs * 1000 / chunkCount,
                featureMs == 0 ? 0 : plugMs / featureMs * 100,
                plugs.sum(), plugs.sum() / (double) chunkCount,
                recordedWrites.sum(), recordedWrites.sum() / (double) chunkCount);
    }
}
