package traben.flowing_fluids.mixin.mixins;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import traben.flowing_fluids.FFRiverFlowClient;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.config.FFConfig;

//#if MC >= 26.1
//$$ @Mixin(value = net.minecraft.client.renderer.block.FluidRenderer.class, priority = 1001)
//#else
@Mixin(value = net.minecraft.client.renderer.block.LiquidBlockRenderer.class, priority = 1001)
//#endif

public abstract class MixinLiquidBlockRenderer {

    /** Hides the flowing texture's direction, or shows the river current, see {@link FFRiverFlowClient#alterRenderFlow}. */
    @ModifyVariable(
            method = "tesselate",
            at = @At(value = "INVOKE_ASSIGN",
                    target = "Lnet/minecraft/world/level/material/FluidState;getFlow(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;",
                    shift = At.Shift.AFTER)
            , ordinal = 0
    )
    private Vec3 ff$alterFlowDir(final Vec3 value, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) FluidState fluidState) {
        return FFRiverFlowClient.alterRenderFlow(value, pos, fluidState);
    }

    /**
     * Debug water level tinting: replaces the red tint of the fluid with the red of its level's colour, ff$g and ff$h do the
     * same for green and blue, see {@link FFConfig#waterLevelColours}.
     */
    @ModifyVariable(method = "tesselate", at = @At(value = "STORE"), ordinal = 0)
    private float ff$f(final float value, @Local(argsOnly = true) FluidState fluidState) {
        if (FlowingFluids.config.enableMod && FlowingFluids.config.debugWaterLevelColours) {
            return (FFConfig.waterLevelColours[fluidState.getAmount()-1] >> 16 & 255) / 255.0F;
        }
        return value;
    }
    /** The green part of the debug water level tint, see {@link #ff$f}. */
    @ModifyVariable(method = "tesselate", at = @At(value = "STORE"), ordinal = 1)
    private float ff$g(final float value, @Local(argsOnly = true) FluidState fluidState) {
        if (FlowingFluids.config.enableMod && FlowingFluids.config.debugWaterLevelColours) {
            return (FFConfig.waterLevelColours[fluidState.getAmount()-1] >> 8 & 255) / 255.0F;
        }
        return value;
    }
    /** The blue part of the debug water level tint, see {@link #ff$f}. */
    @ModifyVariable(method = "tesselate", at = @At(value = "STORE"), ordinal = 2)
    private float ff$h(final float value, @Local(argsOnly = true) FluidState fluidState) {
        if (FlowingFluids.config.enableMod && FlowingFluids.config.debugWaterLevelColours) {
            return (FFConfig.waterLevelColours[fluidState.getAmount()-1] & 255) / 255.0F;
        }
        return value;
    }

}
