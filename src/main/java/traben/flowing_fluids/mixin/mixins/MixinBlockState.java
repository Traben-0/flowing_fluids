package traben.flowing_fluids.mixin.mixins;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFStateSharingStats;
import traben.flowing_fluids.FFWaterlogging;
import traben.flowing_fluids.FlowingFluids;

/**
 * Block state support for leveled waterlogging, and random ticking for fluid blocks. Partially waterlogged states
 * share the shapes and caches of their full level state, as the level never changes them, which saves both the memory
 * and the time to build them for the extra states.
 */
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


    /** Fluid blocks of allowed fluids always random tick, for random settling, evaporation and refilling. */
    @Inject(method = "isRandomlyTicking", at = @At(value = "RETURN"), cancellable = true)
    private void flowing_fluids$overrideRandomTickCheck(final CallbackInfoReturnable<Boolean> cir) {
        if (liquid
                && FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(getFluidState())) {
            cir.setReturnValue(true);
        }
    }

    /**
     * Partially waterlogged states hold flowing water of their level, rather than the source water vanilla gives them.
     */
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

    /**
     * Passes the full level state to the block's shape methods, see the comment above. Cached per state, as shapes are
     * queried constantly.
     */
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

    /*
     * The cache holds the collision shape, face sturdiness etc, which blocks give straight from the passed state, so it
     * is built from the full level state, like the shapes above. Partial levels then hold exactly the same cache as their
     * full level state, so they share its cache object rather than each building their own copy.
     */

    @Shadow
    private BlockBehaviour.BlockStateBase.Cache cache;

    /**
     * Builds the cache from the full level state, or takes the full level state's cache if it already has one, see the
     * comment above.
     */
    @WrapOperation(method = "initCache", at = @At(value = "NEW",
            target = "(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase$Cache;"))
    private BlockBehaviour.BlockStateBase.Cache ff$cacheOfFullWaterlogLevel(final BlockState state,
                                                                           final Operation<BlockBehaviour.BlockStateBase.Cache> original) {
        BlockState fullLevel = FFWaterlogging.withDefaultLevel(state);
        if (fullLevel != state) {
            BlockBehaviour.BlockStateBase.Cache shared = ((MixinBlockState) (Object) fullLevel).cache;
            if (shared != null) {
                FFStateSharingStats.SHARED_CACHES.incrementAndGet();
                return shared;
            }
        }
        return original.call(fullLevel);
    }

    //#if MC >= 12102
    @Shadow
    private VoxelShape occlusionShape;

    @Shadow
    private VoxelShape[] occlusionShapesByFace;
    //#endif

    /**
     * States are usually initialised in order, where the partial levels come before their full level, so the full level
     * hands its freshly built cache to them once built. This also replaces caches from before a tag reload.
     */
    @Inject(method = "initCache", at = @At(value = "TAIL"))
    private void ff$shareCacheWithPartialWaterlogLevels(final CallbackInfo ci) {
        BlockState self = (BlockState) (Object) this;
        if (cache == null
                || !self.hasProperty(FFWaterlogging.WATERLOG_LEVEL)
                || self.getValue(FFWaterlogging.WATERLOG_LEVEL) != FFWaterlogging.FULL
                || !self.getValue(BlockStateProperties.WATERLOGGED)) return;

        for (int level = 1; level < FFWaterlogging.FULL; level++) {
            MixinBlockState partial = (MixinBlockState) (Object) self.setValue(FFWaterlogging.WATERLOG_LEVEL, level);
            if (partial.cache != cache) {
                partial.cache = cache;
                FFStateSharingStats.SHARED_CACHES.incrementAndGet();
            }
            //#if MC >= 12102
            // only once the partial level has built its own, they are the same as the level never changes a shape
            if (partial.occlusionShapesByFace != null) {
                partial.occlusionShape = occlusionShape;
                partial.occlusionShapesByFace = occlusionShapesByFace;
            }
            //#endif
        }
    }


}
