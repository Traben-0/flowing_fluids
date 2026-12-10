package traben.flowing_fluids.mixin.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import traben.flowing_fluids.FFWaterlogging;

@Mixin(Block.class)
public abstract class MixinBlock {

    // adds the waterlog level property to every block using the vanilla waterlogged property, after it declared its own properties
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;createBlockStateDefinition(Lnet/minecraft/world/level/block/state/StateDefinition$Builder;)V"))
    private void ff$addWaterlogLevel(final Block instance, final StateDefinition.Builder<Block, BlockState> builder, final Operation<Void> original) {
        original.call(instance, builder);
        FFWaterlogging.addLevelPropertyIfWaterloggable(((StateDefinitionBuilderAccessor) builder).ff$getProperties(), builder);
    }

    // default states must be full, so vanilla's setValue(WATERLOGGED, true) always means a full waterlogged block
    @ModifyVariable(method = "registerDefaultState", at = @At("HEAD"), argsOnly = true)
    private BlockState ff$defaultFullWaterlogLevel(final BlockState state) {
        return FFWaterlogging.withDefaultLevel(state);
    }
}
