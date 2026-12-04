package traben.flowing_fluids;

import net.minecraft.world.level.LevelReader;

/**
 * Implemented by every {@link net.minecraft.world.level.material.FlowingFluid} via MixinFlowingFluid, to reach its
 * protected methods from elsewhere.
 */
public interface FFFlowingFluid {

    /** @return the fluid's drop off, the least amount it flows in, 1 for water and 2 for lava in the overworld */
    int ff$getDropOff(LevelReader level);
}
