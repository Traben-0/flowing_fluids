package traben.flowing_fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * Implemented by every {@link net.minecraft.world.level.material.FlowingFluid} via MixinFlowingFluid, to reach its
 * protected methods from elsewhere.
 */
public interface FFFlowingFluid {

    /** @return the fluid's drop off, the least amount it flows in, 1 for water and 2 for lava in the overworld */
    int ff$getDropOff(LevelReader level);

    /**
     * Runs the mod's finite flow tick in place of the fluid's own tick, see MixinFlowingFluid. Fluids whose class
     * overrides the tick without calling it, such as TerraFirmaCraft's, call this from their own mixin.
     *
     * @param state the block state at the position
     * @return true if the fluid's own tick must not run, false if the mod is disabled or ignores this fluid
     */
    boolean ff$tick(Level level, BlockPos pos, BlockState state, FluidState fluidState);
}
