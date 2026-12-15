package traben.flowing_fluids;

import java.util.concurrent.atomic.LongAdder;

/**
 * Optional timing for the river current, see {@link FFRiverFlow}, toggled by the "~debug river_flow_timer" command.
 * Work happens on world gen, background and main threads at once, so times are summed across threads, not wall clock.
 */
public final class RiverFlowTimer {

    /** Whether timing is on, checked before any timing work so it costs nothing while off. */
    public static volatile boolean enabled = false;

    /** Chunks whose cells were computed, by any path. */
    public static final LongAdder cellChunks = new LongAdder();
    /** Of those, ruled out by the cheap noise test before any biome lookups. */
    public static final LongAdder skippedByNoise = new LongAdder();
    /** Of those, with no river biome found in range. */
    public static final LongAdder noRiverBiome = new LongAdder();
    /** Of those, with a current somewhere. */
    public static final LongAdder withCurrent = new LongAdder();
    /** Chunks skipped by the noise test that did have a river biome in range, only checked while timing. */
    public static final LongAdder noiseTestMisses = new LongAdder();
    /** Time spent computing cells, and of that, tracing the river's direction in chunks with a current. */
    public static final LongAdder cellNanos = new LongAdder();
    public static final LongAdder traceNanos = new LongAdder();

    /** Chunks whose 16 biome flags were looked up from the biome source. */
    public static final LongAdder biomeChunks = new LongAdder();
    /** Time spent looking up biome flags. */
    public static final LongAdder biomeNanos = new LongAdder();

    /** 6x6 grids assembled, by path. */
    public static final LongAdder gridsOnWorldGen = new LongAdder();
    public static final LongAdder gridsInBackground = new LongAdder();
    /** Time spent assembling grids, including computing any cells they needed. */
    public static final LongAdder gridNanos = new LongAdder();

    /** Chunk sends that found the grid ready, and ones that had to wait for the background. */
    public static final LongAdder sendsReady = new LongAdder();
    public static final LongAdder sendsLate = new LongAdder();
    /** Main thread lookups, for entities or water wheels, that found the chunk not ready yet. */
    public static final LongAdder lookupMisses = new LongAdder();

    private RiverFlowTimer() {
    }

    /** Clears all counters. */
    public static void reset() {
        for (LongAdder adder : new LongAdder[]{cellChunks, skippedByNoise, noRiverBiome, withCurrent, noiseTestMisses,
                cellNanos, traceNanos, biomeChunks, biomeNanos, gridsOnWorldGen, gridsInBackground, gridNanos,
                sendsReady, sendsLate, lookupMisses}) {
            adder.reset();
        }
    }

    private static double ms(LongAdder nanos) {
        return nanos.sum() / 1_000_000.0;
    }

    private static double usPer(LongAdder nanos, long count) {
        return count == 0 ? 0 : nanos.sum() / 1000.0 / count;
    }

    /** The counters as a readable summary for chat, with averages and the current cache sizes. */
    public static String results() {
        long cells = cellChunks.sum();
        long biomes = biomeChunks.sum();
        long grids = gridsOnWorldGen.sum() + gridsInBackground.sum();
        if (cells == 0 && grids == 0) {
            return "No river current data has been computed while the timer was on. Load some new chunks to get results.";
        }
        return String.format("""
                        Chunks computed: %d (%.1f µs per chunk, %.1f ms total)
                         - ruled out by noise test: %d
                         - no river biome in range: %d
                         - with a current: %d (tracing %.1f µs per chunk)
                         - noise test misses (should be 0): %d
                        Biome flag lookups: %d chunks (%.1f µs per chunk, %.1f ms total)
                        Grids assembled: %d (%d on world gen, %d in background), %.1f µs per grid including the above
                        Chunk sends: %d ready, %d late (sent after the background finished)
                        Main thread lookups not ready yet: %d
                        Cache sizes: %s""",
                cells, usPer(cellNanos, cells), ms(cellNanos),
                skippedByNoise.sum(),
                noRiverBiome.sum(),
                withCurrent.sum(), usPer(traceNanos, withCurrent.sum()),
                noiseTestMisses.sum(),
                biomes, usPer(biomeNanos, biomes), ms(biomeNanos),
                grids, gridsOnWorldGen.sum(), gridsInBackground.sum(), usPer(gridNanos, grids),
                sendsReady.sum(), sendsLate.sum(),
                lookupMisses.sum(),
                FFRiverFlow.cacheSizes());
    }
}
