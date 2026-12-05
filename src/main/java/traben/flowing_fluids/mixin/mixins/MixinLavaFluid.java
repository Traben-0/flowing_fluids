package traben.flowing_fluids.mixin.mixins;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FlowingFluids;

import java.util.concurrent.ThreadLocalRandom;

@Mixin(LavaFluid.class)
public abstract class MixinLavaFluid extends FlowingFluid {

    //#if MC >= 26.4
    //$$ protected MixinLavaFluid(final Fluid.Properties properties) {
    //$$     super(properties);
    //$$ }
    //#endif

    @Inject(method = "canBeReplacedWith", at = @At(value = "RETURN"), cancellable = true)
    private void flowing_fluids$removeHeightCheck(final FluidState fluidState, final BlockGetter blockGetter, final BlockPos blockPos,
            //#if MC >= 26.4
            //$$ final FluidState other,
            //#else
            final Fluid other,
            //#endif
            final Direction direction, final CallbackInfoReturnable<Boolean> cir) {
        if (FlowingFluids.config.enableMod
                && !cir.getReturnValue()
                && FlowingFluids.config.isFluidAllowed(this)
        ) {
            //#if MC >= 26.4
            //$$ cir.setReturnValue(other.getType() == Fluids.WATER);
            //#else
            cir.setReturnValue(FFFluidUtils.isSame(other, Fluids.WATER));
            //#endif
        }
    }

    @Inject(method = "beforeDestroyingBlock", at = @At(value = "HEAD"), cancellable = true)
    private void ff$fizzOnlyForNonLava(final LevelAccessor level, final BlockPos pos, final BlockState state, final CallbackInfo ci) {
        if (FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(this)
                && FFFluidUtils.isSame(this, state.getFluidState().getType())) {
            ci.cancel();
        }
    }

    @Inject(method = "getSlopeFindDistance", at = @At(value = "RETURN"), cancellable = true)
    private void ff$modifySlopeDistance(final LevelReader level, final CallbackInfoReturnable<Integer> cir) {
        if (FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(this)) {
            cir.setReturnValue(FFFluidUtils.clamp(FFFluidUtils.dimensionEvaporatesWaterVanilla(level)
                    ? FlowingFluids.config.lavaNetherFlowDistance
                    : FlowingFluids.config.lavaFlowDistance,
                    1,8));
        }
    }

    @Inject(method = "getTickDelay", at = @At(value = "RETURN"), cancellable = true)
    private void ff$modifyTickDelay(final LevelReader level, final CallbackInfoReturnable<Integer> cir) {
        if (FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(this)) {
            int value = FFFluidUtils.clamp(FFFluidUtils.dimensionEvaporatesWaterVanilla(level)
                            ? FlowingFluids.config.lavaNetherTickDelay
                            : FlowingFluids.config.lavaTickDelay,
                    1,255);

            if (FlowingFluids.config.tickDelaySpread > 0) {
                // randomly vary the tick delay a bit to spread out the updates, this will sadly affect flow behaviour
                // somewhat but is necessary to avoid extreme lag spikes
                value -= ThreadLocalRandom.current().nextInt(FlowingFluids.config.tickDelaySpread + 1);
            }
            cir.setReturnValue(value);
        }
    }

    @Inject(method = "randomTick", at = @At(value = "HEAD"))
    private void ff$callSuper(
            //#if MC > 12100
            ServerLevel level,
            //#else
            //$$ Level level,
            //#endif
            final BlockPos pos, final FluidState state, final RandomSource random, final CallbackInfo ci) {
        if (FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(this)) {
            super.randomTick(level, pos, state, random);
        }
    }

    // lava flowing down onto water to make stone uses up lava in MixinFlowingFluid#flowing_fluids$checkAndFlowDown
}
