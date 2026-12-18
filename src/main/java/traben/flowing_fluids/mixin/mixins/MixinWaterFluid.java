package traben.flowing_fluids.mixin.mixins;


import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.WaterFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFWaterBehaviour;
import traben.flowing_fluids.FlowingFluids;


/**
 * Water's settings, and the random tick interactions that add or remove water from the world, see
 * {@link FFWaterBehaviour}, which shares them with the fluids that behave as water.
 */
@Mixin(WaterFluid.class)
public abstract class MixinWaterFluid extends FlowingFluid {

    //#if MC >= 26.4
    //$$ protected MixinWaterFluid(final Fluid.Properties properties) {
    //$$     super(properties);
    //$$ }
    //#endif

    /** Random tick interactions of water, after the random settling in MixinFlowingFluid, see {@link FFWaterBehaviour#randomTick}. */
    @Override
    protected void randomTick(
            //#if MC > 12100
            ServerLevel level,
            //#else
            //$$ Level level,
            //#endif
            final BlockPos blockPos, final FluidState fluidState, final RandomSource randomSource) {
        super.randomTick(level, blockPos, fluidState, randomSource);
        FFWaterBehaviour.randomTick(this, level, blockPos, fluidState);
    }

    /** The configured slope search distance for water. */
    @Inject(method = "getSlopeFindDistance", at = @At(value = "RETURN"), cancellable = true)
    private void ff$modifySlopeDistance(final LevelReader level, final CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(FFWaterBehaviour.slopeFindDistance(this, cir.getReturnValue()));
    }

    /** The configured tick delay for water, minus a random spread when auto performance sets one. */
    @Inject(method = "getTickDelay", at = @At(value = "RETURN"), cancellable = true)
    private void ff$modifyTickDelay(final LevelReader level, final CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(FFWaterBehaviour.tickDelay(this, cir.getReturnValue()));
    }

    /**
     * Silences vanilla's flowing water ambience while the mod is enabled, as finite water is nearly always flowing, the
     * mod plays its own flow sounds instead, see {@link traben.flowing_fluids.FFFluidUtils#playFlowSound}.
     */
    @WrapWithCondition(method = "animateTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"))
    private boolean ff$cancelWaterSounds(Level instance, double d, double e, double f, SoundEvent arg, SoundSource arg2, float g, float h, boolean bl) {
        return !FlowingFluids.config.enableMod;
    }
}
