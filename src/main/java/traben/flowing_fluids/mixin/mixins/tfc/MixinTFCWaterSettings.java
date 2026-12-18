package traben.flowing_fluids.mixin.mixins.tfc;

import org.spongepowered.asm.mixin.Mixin;

//#if !TFC
import traben.flowing_fluids.mixin.CancelTarget;

@Mixin(CancelTarget.class)
public abstract class MixinTFCWaterSettings {
}
//#else
//$$
//$$ import net.minecraft.world.level.LevelReader;
//$$ import net.minecraft.world.level.material.Fluid;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$ import traben.flowing_fluids.FFFluidUtils;
//$$ import traben.flowing_fluids.FFTerraFirmaCraft;
//$$ import traben.flowing_fluids.FFWaterBehaviour;
//#if FORGE
//$$ import net.minecraftforge.fluids.ForgeFlowingFluid;
//#else
//$$ import net.neoforged.neoforge.fluids.BaseFlowingFluid;
//#endif
//$$
//$$ /**
//$$  * Water's configured tick delay and slope search distance, for TerraFirmaCraft's fluids that behave as water, salt and
//$$  * spring water, see MixinTFCMixingFluid. Their class doesn't declare these, they come from the loader's flowing fluid
//$$  * class, so they are changed there, for TerraFirmaCraft's fluids only.
//$$  */
//#if FORGE
//$$ @Mixin(ForgeFlowingFluid.class)
//#else
//$$ @Mixin(BaseFlowingFluid.class)
//#endif
//$$ public abstract class MixinTFCWaterSettings {
//$$
//$$     @Inject(method = "getTickDelay", at = @At(value = "RETURN"), cancellable = true)
//$$     private void ff$tfcWaterTickDelay(final LevelReader level, final CallbackInfoReturnable<Integer> cir) {
//$$         if (ff$isTFCWaterLike()) cir.setReturnValue(FFWaterBehaviour.tickDelay((Fluid) (Object) this, cir.getReturnValue()));
//$$     }
//$$
//$$     @Inject(method = "getSlopeFindDistance", at = @At(value = "RETURN"), cancellable = true)
//$$     private void ff$tfcWaterSlopeFindDistance(final LevelReader level, final CallbackInfoReturnable<Integer> cir) {
//$$         if (ff$isTFCWaterLike()) cir.setReturnValue(FFWaterBehaviour.slopeFindDistance((Fluid) (Object) this, cir.getReturnValue()));
//$$     }
//$$
//$$     /** Whether this is one of TerraFirmaCraft's fluids that behaves as water, never touching its classes without it. */
//$$     @Unique
//$$     private boolean ff$isTFCWaterLike() {
//$$         Fluid fluid = (Fluid) (Object) this;
//$$         return FFTerraFirmaCraft.active() && FFTerraFirmaCraft.isMixingFluid(fluid) && FFFluidUtils.isWaterLike(fluid);
//$$     }
//$$ }
//#endif
