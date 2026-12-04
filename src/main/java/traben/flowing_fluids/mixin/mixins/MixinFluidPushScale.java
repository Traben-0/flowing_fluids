package traben.flowing_fluids.mixin.mixins;

import org.spongepowered.asm.mixin.Mixin;
import traben.flowing_fluids.FlowingFluids;
import org.spongepowered.asm.mixin.injection.At;
//#if MC >= 26.1
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//#elseif FORGE || NEOFORGE
//$$ import com.llamalad7.mixinextras.injector.ModifyReturnValue;
//#else
import traben.flowing_fluids.mixin.CancelTarget;
//#endif

/**
 * Scales how hard flowing fluids push entities by the flowing_texture_speed setting, for the versions and loaders
 * where {@link MixinWaterPushing} can't: from 26.1 the push is applied per fluid by EntityFluidInteraction, and before
 * that Forge and NeoForge take the motion scale from their FluidType.
 */
//#if MC >= 26.3
//$$ @Mixin(targets = "net.minecraft.world.entity.EntityFluidInteraction$CurrentAccumulator")
//#elseif MC >= 26.1
//$$ @Mixin(targets = "net.minecraft.world.entity.EntityFluidInteraction$Tracker")
//#elseif FORGE
//$$ @Mixin(value = net.minecraftforge.fluids.FluidType.class, remap = false)
//#elseif NEOFORGE
//$$ @Mixin(value = net.neoforged.neoforge.fluids.FluidType.class, remap = false)
//#else
// fabric before 26.1 is handled by MixinWaterPushing
@Mixin(CancelTarget.class)
//#endif
public abstract class MixinFluidPushScale {

    //#if MC >= 26.3
    //$$ @ModifyVariable(method = "applyTo", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    //$$ private double ff$scalePush(final double motionScale) {
    //$$     return motionScale * FlowingFluids.flowingTextureSpeed();
    //$$ }
    //#elseif MC >= 26.1
    //$$ @ModifyVariable(method = "applyCurrentTo", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    //$$ private double ff$scalePush(final double motionScale) {
    //$$     return motionScale * FlowingFluids.flowingTextureSpeed();
    //$$ }
    //#elseif FORGE || NEOFORGE
    //$$ @ModifyReturnValue(method = "motionScale", at = @At("RETURN"), remap = false, require = 0)
    //$$ private double ff$scalePush(final double motionScale) {
    //$$     return motionScale * FlowingFluids.flowingTextureSpeed();
    //$$ }
    //#endif
}
