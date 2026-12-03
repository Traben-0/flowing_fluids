package traben.flowing_fluids;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.jetbrains.annotations.Nullable;

/**
 * Added to WorldGenRegion by MixinWorldGenRegion. Keeps the positions world gen wrote outside the centre chunk
 * that could let a fluid flow, so the fluid plugging can check them after the feature step.
 */
public interface FFWorldGenWriteTracker {

    /** @return the recorded positions, as BlockPos longs, and clears them; null if there are none. */
    @Nullable LongArrayList ff$takeRecordedWrites();

    void ff$setFeatureStartNanos(long nanos);

    long ff$getFeatureStartNanos();
}
