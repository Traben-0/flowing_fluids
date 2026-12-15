package traben.flowing_fluids.mixin.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FFWaterlogging;

@Mixin(ServerLevel.class)
public abstract class MixinServerLevel {

    /**
     * Vanilla waterloggable blocks always schedule source water ticks, partially waterlogged blocks hold flowing water,
     * so allow those ticks to run for the same fluid in leveled waterloggable blocks.
     */
    @WrapOperation(method = "tickFluid", at = @At(value = "INVOKE",
            //#if MC >= 26.1
            //$$ // FluidState.is() became a generic method in 26.1, so its descriptor takes an erased Object
            //$$ target = "Lnet/minecraft/world/level/material/FluidState;is(Ljava/lang/Object;)Z"))
            //#else
            target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/world/level/material/Fluid;)Z"))
            //#endif
    private boolean ff$tickPartialWaterlogs(final FluidState instance,
                                            //#if MC >= 26.1
                                            //$$ final Object type,
                                            //#else
                                            final Fluid type,
                                            //#endif
                                            final Operation<Boolean> original,
                                            @Local(argsOnly = true) final BlockPos pos) {
        if (original.call(instance, type)) return true;

        return !instance.isEmpty()
                && FFFluidUtils.isSame(instance.getType(), (Fluid) type)
                && FFWaterlogging.isLeveled(((ServerLevel) (Object) this).getBlockState(pos));
    }
}
