package traben.flowing_fluids.mixin.mixins.tfc;

import org.spongepowered.asm.mixin.Mixin;

//#if !TFC
import traben.flowing_fluids.mixin.CancelTarget;

@Mixin(CancelTarget.class)
public abstract class MixinTFCMixingFluid {
}
//#else
//$$
//$$ import net.dries007.tfc.common.fluids.MixingFluid;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.util.RandomSource;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.material.FlowingFluid;
//$$ import net.minecraft.world.level.material.FluidState;
//$$ import org.spongepowered.asm.mixin.Pseudo;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$ import traben.flowing_fluids.FFFlowingFluid;
//$$ import traben.flowing_fluids.FFFluidUtils;
//$$ import traben.flowing_fluids.FFTerraFirmaCraft;
//$$ import traben.flowing_fluids.FFWaterBehaviour;
//$$
//$$ /**
//$$  * TerraFirmaCraft's water like fluids: salt and spring water, and its brine, dyes, oils, alcohols and so on, are all a
//$$  * MixingFluid. It replaces the fluid tick, to let fluids mix, without calling the tick the mod replaces in
//$$  * MixinFlowingFluid, so they kept flowing as infinite vanilla fluids, issues #14 and #161.
//$$  * <p>
//$$  * This runs the mod's finite flow in its place, and gives the ones that behave as water, salt and spring water, see
//$$  * {@link FFFluidUtils#isWaterLike}, water's world interactions, e.g. infinite oceans, rain and evaporation, see
//$$  * {@link FFWaterBehaviour}, as their class is not water's, and water's settings, see MixinTFCWaterSettings. Its
//$$  * molten metals are another class, which keeps the tick, and its river water is water's class.
//$$  * <p>
//$$  * The random tick is added to it, overriding the one every fluid has, see MixinFlowingFluid. This extends
//$$  * FlowingFluid rather than the loader's class between them, as the access widener makes some of FlowingFluid's
//$$  * methods public, which the loader's class still overrides as protected.
//$$  */
//$$ @Pseudo
//$$ @Mixin(MixingFluid.class)
//$$ public abstract class MixinTFCMixingFluid extends FlowingFluid {
//$$
//$$     /** The mod's finite flow tick instead of TerraFirmaCraft's mixing tick, see {@link FFFlowingFluid#ff$tick}. */
//$$     @Inject(method = "tick", at = @At(value = "HEAD"), cancellable = true)
//$$     private void ff$finiteTick(final Level level, final BlockPos pos, final FluidState fluidState, final CallbackInfo ci) {
//$$         if (FFTerraFirmaCraft.active() && ((FFFlowingFluid) this).ff$tick(level, pos, level.getBlockState(pos), fluidState)) ci.cancel();
//$$     }
//$$
//$$     /** The random settling of every fluid, then water's random tick interactions for those that behave as water. */
//$$     @Override
//$$     protected void randomTick(final Level level, final BlockPos pos, final FluidState fluidState, final RandomSource random) {
//$$         super.randomTick(level, pos, fluidState, random);
//$$         if (FFTerraFirmaCraft.active() && FFFluidUtils.isWaterLike(this)) FFWaterBehaviour.randomTick(this, level, pos, fluidState);
//$$     }
//$$ }
//#endif
