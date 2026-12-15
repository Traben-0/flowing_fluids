package traben.flowing_fluids;

import net.minecraft.core.BlockPos;

import java.util.Map;
import java.util.Set;

/** Added to levels by MixinLevel, holds the positions where block entities listen for fluid flowing, see {@link IFFFlowListener}. */
public interface FFFlowListenerLevel {
    /** The listening block entities' positions, by the position whose flow they want to hear about. */
    Map<BlockPos, Set<BlockPos>> ff$getFlowListenerPositions();
}
