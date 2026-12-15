package traben.flowing_fluids.mixin.mixins;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import traben.flowing_fluids.FFWaterlogging;

import java.util.function.Function;

@Mixin(Block.class)
public abstract class MixinBlock {

    // the waterlog level property itself is added in MixinStateDefinitionBuilder

    /**
     * Default states must be full, so vanilla's setValue(WATERLOGGED, true) always means a full waterlogged block.
     */
    @ModifyVariable(method = "registerDefaultState", at = @At("HEAD"), argsOnly = true)
    private BlockState ff$defaultFullWaterlogLevel(final BlockState state) {
        return FFWaterlogging.withDefaultLevel(state);
    }

    /**
     * Blocks precompute a shape for each of their states, the level never changes a shape, so partial levels take the
     * shape of their full level state rather than each building their own copy, see MixinBlockState for shape queries.
     */
    @ModifyVariable(method = {
            //#if MC >= 12105
            "getShapeForEachState(Ljava/util/function/Function;)Ljava/util/function/Function;",
            "getShapeForEachState(Ljava/util/function/Function;[Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/util/function/Function;",
            //#else
            //$$ "getShapeForEachState(Ljava/util/function/Function;)Lcom/google/common/collect/ImmutableMap;",
            //#endif
    }, at = @At("HEAD"), argsOnly = true)
    private Function<BlockState, VoxelShape> ff$shapesOfFullWaterlogLevel(final Function<BlockState, VoxelShape> shapes) {
        return FFWaterlogging.shapesOfFullLevel(((Block) (Object) this).getStateDefinition(), shapes);
    }
}
