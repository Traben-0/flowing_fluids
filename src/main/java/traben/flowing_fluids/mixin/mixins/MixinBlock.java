package traben.flowing_fluids.mixin.mixins;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import traben.flowing_fluids.FFWaterlogging;

@Mixin(Block.class)
public abstract class MixinBlock {

    // the waterlog level property itself is added in MixinStateDefinitionBuilder

    // default states must be full, so vanilla's setValue(WATERLOGGED, true) always means a full waterlogged block
    @ModifyVariable(method = "registerDefaultState", at = @At("HEAD"), argsOnly = true)
    private BlockState ff$defaultFullWaterlogLevel(final BlockState state) {
        return FFWaterlogging.withDefaultLevel(state);
    }
}
