package traben.flowing_fluids.mixin.mixins;

//#if NEOFORGE && MC >= 26.2 || FORGE && MC >= 26.2
//$$ import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
//#endif
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;
import traben.flowing_fluids.FFFlowListenerLevel;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FFWaterlogging;
import traben.flowing_fluids.IFFFlowListener;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Mixin(Level.class)
public abstract class MixinLevel implements FFFlowListenerLevel {

    // Forge and NeoForge 26.2 set the block without reading the old state first, so this reads the one it replaces
    //#if NEOFORGE && MC >= 26.2 || FORGE && MC >= 26.2
    //$$ @ModifyExpressionValue(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
    //$$         at = @At(value = "INVOKE",
    //$$                 target = "Lnet/minecraft/world/level/chunk/LevelChunk;setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Lnet/minecraft/world/level/block/state/BlockState;"))
    //$$ private BlockState flowing_fluids$displaceFluids(final BlockState originalState,
    //$$                                                   @Local(argsOnly = true) final BlockPos pos,
    //$$                                                   @Local(argsOnly = true) final BlockState state,
    //$$                                                   @Local(argsOnly = true, ordinal = 0) final int flags,
    //$$                                                   @Local final LevelChunk levelChunk) {
    //$$     if (originalState != null) {
    //$$         FFFluidUtils.displaceFluids((Level) (Object) this, pos, state, flags, levelChunk, originalState);
    //$$     }
    //$$     return originalState;
    //$$ }
    //#else
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private void flowing_fluids$displaceFluids(final BlockPos pos, final BlockState state, final int flags, final int recursionLeft, final CallbackInfoReturnable<Boolean> cir, @Local final LevelChunk levelChunk, @Local(ordinal = 1) final BlockState originalState) {
        FFFluidUtils.displaceFluids((Level) (Object) this, pos, state, flags, levelChunk, originalState);
    }
    //#endif

    // vanilla drains waterloggables with setValue(WATERLOGGED, false) and doesn't know about the water level,
    // keep dry states at the full level so a later vanilla setValue(WATERLOGGED, true) fills them completely
    @ModifyVariable(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), argsOnly = true)
    private BlockState flowing_fluids$normalizeDryWaterlogLevel(final BlockState state) {
        return FFWaterlogging.normalize(state);
    }

    @Unique
    Object2ObjectOpenHashMap<BlockPos, Set<BlockPos>> ff$flowListenerPositions = null;

    @Override
    public Map<BlockPos, Set<BlockPos>> ff$getFlowListenerPositions() {
        if (ff$flowListenerPositions == null) {
            ff$flowListenerPositions = new Object2ObjectOpenHashMap<>();
        }
        return ff$flowListenerPositions;
    }

}
