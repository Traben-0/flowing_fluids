package traben.flowing_fluids.mixin.mixins;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFWaterlogging;
import traben.flowing_fluids.FlowingFluids;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinBlockState extends StateHolder<Block, BlockState> {


    @SuppressWarnings("DeprecatedIsStillUsed")
    @Shadow
    @Final
    @Deprecated
    private boolean liquid;

    @Shadow
    public abstract FluidState getFluidState();

    @Shadow
    private FluidState fluidState;

    protected MixinBlockState() {super(null, null, null);}


    @Inject(method = "isRandomlyTicking", at = @At(value = "RETURN"), cancellable = true)
    private void flowing_fluids$overrideRandomTickCheck(final CallbackInfoReturnable<Boolean> cir) {
        if (liquid
                && FlowingFluids.config.enableMod
                && FlowingFluids.config.isFluidAllowed(getFluidState())) {
            cir.setReturnValue(true);
        }
    }

    // partially waterlogged states hold flowing water of their level, rather than the source water vanilla gives them
    @Inject(method = "initCache", at = @At(value = "TAIL"))
    private void flowing_fluids$partialWaterlogFluidState(final CallbackInfo ci) {
        this.fluidState = FFWaterlogging.adjustCachedFluidState((BlockState) (Object) this, this.fluidState);
    }


}
