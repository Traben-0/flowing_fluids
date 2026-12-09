package traben.flowing_fluids.mixin.mixins;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFWaterlogging;
import traben.flowing_fluids.FlowingFluids;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinBlockState extends StateHolder<Block, BlockState> {


    @SuppressWarnings("DeprecatedIsStillUsed")
    @Shadow
    @Final
    @Deprecated
    private boolean liquid;

    @Shadow
    public abstract FluidState getFluidState();

    @Shadow
    private FluidState fluidState;

    protected MixinBlockState() {super(null, null, null);}


    @Inject(method = "isRandomlyTicking", at = @At(value = "RETURN"), cancellable = true)
    private void flowing_fluids$overrideRandomTickCheck(final CallbackInfoReturnable<Boolean> cir) {
        if (liquid
                && FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(getFluidState())) {
            cir.setReturnValue(true);
        }
    }

    // partially waterlogged states hold flowing water of their level, rather than the source water vanilla gives them
    @Inject(method = "initCache", at = @At(value = "TAIL"))
    private void flowing_fluids$partialWaterlogFluidState(final CallbackInfo ci) {
        this.fluidState = FFWaterlogging.adjustCachedFluidState((BlockState) (Object) this, this.fluidState);
    }

    /*
     * The waterlog level never changes a block's shape, but some blocks look their shapes up in maps keyed by block
     * states they built themselves from their default state, which always has the full level. Such a lookup finds no
     * shape for a partial level and returns null, crashing the game as the block state caches are built
     * (e.g. vanilla walls before 1.21.5, or Supplementaries' wicker fence, issue #202).
     * So blocks are only ever asked for the shapes of the same state at the full level.
     */

    @Unique
    private BlockState ff$shapeState = null;

    @ModifyExpressionValue(method = {
            "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            "getBlockSupportShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            "getVisualShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            "getInteractionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            //#if MC < 12102
            //$$ "getOcclusionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            //#endif
    }, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase;asState()Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState ff$shapeOfFullWaterlogLevel(final BlockState original) {
        BlockState shapeState = ff$shapeState;
        if (shapeState == null) {
            // the state itself if it has no waterlog level, cached as this is a very hot path
            shapeState = FFWaterlogging.withDefaultLevel(original);
            ff$shapeState = shapeState;
        }
        return shapeState;
    }

    // the cache holds the collision shape, face sturdiness etc, which blocks give straight from the passed state
    @ModifyArg(method = "initCache", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase$Cache;<init>(Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private BlockState ff$cacheShapesOfFullWaterlogLevel(final BlockState state) {
        return FFWaterlogging.withDefaultLevel(state);
    }


}
