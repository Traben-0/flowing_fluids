package traben.flowing_fluids;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Counts the block state data shared rather than built again for each state, only while block states are built or
 * their caches rebuilt, so tests can confirm each kind of sharing happens.
 * <p>
 * This class must not load any class of the mod that touches Minecraft, it is first used from inside block construction.
 */
public final class FFStateSharingStats {

    /** Partial waterlog level states given their full level state's cache, see MixinBlockState. */
    public static final AtomicInteger SHARED_CACHES = new AtomicInteger();

    /** Shapes of partial waterlog level states taken from their full level state, see MixinBlock. */
    public static final AtomicInteger SHARED_SHAPES = new AtomicInteger();

    /** Neighbour arrays shared between states rather than each state holding its own, see MixinStateHolder. */
    public static final AtomicInteger SHARED_NEIGHBOUR_ARRAYS = new AtomicInteger();

    private FFStateSharingStats() {}
}
