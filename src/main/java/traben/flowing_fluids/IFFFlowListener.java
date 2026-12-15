package traben.flowing_fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluid;

/**
 * A block entity that wants to know when fluid flows nearby, such as a Create water wheel, which only turns while water
 * flows past it. It registers the positions it listens to in {@link FFFlowListenerLevel#ff$getFlowListenerPositions()}.
 */
public interface IFFFlowListener {
    /**
     * Called when fluid flowed at a listened position, see {@link FFFluidUtils#notifyListeners}.
     *
     * @param pos       the position the fluid flowed from, or into for connected placements
     * @param direction the direction of the flow
     * @param downAlso  whether the fluid also flowed down in the same tick
     */
    void ff$acceptRecentFlow(BlockPos pos, Direction direction, Fluid fluid, boolean downAlso);
}
