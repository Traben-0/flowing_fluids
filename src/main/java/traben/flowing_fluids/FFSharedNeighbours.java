package traben.flowing_fluids;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shares the neighbour arrays of block states from 1.21.2 to 1.21.11, as 26.1 does itself.
 * <p>
 * Each state holds, for each of its properties, an array of the states each value of that property leads to. That array
 * is the same for every state that only differs in that property, e.g. the 8 waterlog levels of a block, so once a state
 * definition has built its states they all take the first of each equal array, see
 * {@link traben.flowing_fluids.mixin.mixins.MixinStateDefinition}. Block states compare by identity, so two arrays are
 * equal when they hold the same states in the same order.
 * <p>
 * This is done after the arrays are built, rather than as they are, because FerriteCore replaces the method that builds
 * them, and the arrays with it.
 * <p>
 * This class must not load any class of the mod that touches Minecraft, it is first used from inside block construction.
 */
public final class FFSharedNeighbours {

    private FFSharedNeighbours() {}

    /** Implemented by every state holder, see {@link traben.flowing_fluids.mixin.mixins.MixinStateHolder}. */
    public interface Holder {
        /**
         * Swaps each of this state's neighbour arrays for an equal one in {@code shared}, or adds it there.
         *
         * @param shared the arrays of the definition's states so far, by their contents
         */
        default void ff$shareNeighbours(Map<List<Object>, Object[]> shared) {}
    }

    /** @param states every state of one state definition, once their neighbour arrays are built */
    public static void share(List<?> states) {
        Map<List<Object>, Object[]> shared = new HashMap<>();
        for (Object state : states) {
            if (state instanceof Holder holder) holder.ff$shareNeighbours(shared);
        }
    }
}
