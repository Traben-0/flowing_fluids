package traben.flowing_fluids.mixin.mixins;

import net.minecraft.world.level.block.WallBlock;
import org.spongepowered.asm.mixin.Mixin;

//#if MC < 12105
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//$$ import traben.flowing_fluids.FFWaterlogging;
//#endif

/**
 * Before 1.21.5 walls look their shapes up in maps keyed by the block states they built themselves, which never have a
 * partial waterlog level (see FFWaterlogging#addLevelPropertyIfWaterloggable), so any other level found no shape and
 * crashed the game as the block state caches were built. The level doesn't change the shape, so the lookup uses the
 * same state at the full level.
 * From 1.21.5 walls build a shape for every one of their states, and this changes nothing.
 */
@Mixin(WallBlock.class)
public abstract class MixinWallBlock {
    //#if MC < 12105
    //$$ @ModifyVariable(method = {"getShape", "getCollisionShape"}, at = @At("HEAD"), argsOnly = true)
    //$$ private BlockState ff$shapeOfFullLevel(final BlockState state) {
    //$$     return FFWaterlogging.withDefaultLevel(state);
    //$$ }
    //#endif
}
