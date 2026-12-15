package traben.flowing_fluids.mixin.mixins;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FlowingFluids;
//#if NEOFORGE
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.level.material.FluidState;
//#endif

@Mixin(PistonBaseBlock.class)
public abstract class MixinPistonAirPlacementMarker {

    /**
     * Records the direction a piston is moving blocks in, for the duration of the move, so fluid displaced by the moved
     * blocks is pushed ahead of them, see {@link FlowingFluids#lastPistonMoveDirection}.
     */
    @Inject(method = "moveBlocks", at = @At("HEAD"))
    private void flowing_fluids$handlePistonAirPlacementMarker(Level level, BlockPos blockPos, Direction direction, boolean bl, CallbackInfoReturnable<Boolean> cir) {
        FlowingFluids.lastPistonMoveDirection = bl ? direction : direction.getOpposite();
    }

    /** Clears the piston move direction once the move is done. */
    @Inject(method = "moveBlocks", at = @At("RETURN"))
    private void flowing_fluids$handlePistonAirPlacementMarker2(CallbackInfoReturnable<Boolean> cir) {
        FlowingFluids.lastPistonMoveDirection = null;
    }

    //#if NEOFORGE
    //$$ /**
    //$$  * NeoForge destroys the blocks a piston pushes in BlockState#onDestroyedByPushReaction, which in some versions
    //$$  * (e.g. 21.0 and 21.3, for 1.21 and 1.21.3) removes them with the flags 3 rather than vanilla's 18, which displacement looks for to
    //$$  * push fluid ahead of the piston, so pushed fluid would be deleted. This marks the block being destroyed instead.
    //$$  */
    //$$ @WrapOperation(method = "moveBlocks", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPushReaction(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/material/FluidState;)V"))
    //$$ private void flowing_fluids$markPistonDestroyedBlock(BlockState state, Level level, BlockPos pos, Direction direction,
    //$$                                                     FluidState fluid, Operation<Void> original) {
    //$$     BlockPos previous = FlowingFluids.pistonDestroyingPos;
    //$$     FlowingFluids.pistonDestroyingPos = pos;
    //$$     try {
    //$$         original.call(state, level, pos, direction, fluid);
    //$$     } finally {
    //$$         FlowingFluids.pistonDestroyingPos = previous;
    //$$     }
    //$$ }
    //#endif
}
