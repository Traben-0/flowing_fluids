package traben.flowing_fluids.mixin.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FlowingFluids;

@Mixin(Biome.class)
public class MixinIceCreationCondition {

    /**
     * Vanilla only freezes source water into ice, which with finite water would rarely happen, so flowing water with at
     * least {@code minWaterLevelForIce} levels is treated as freezable too.
     */
    //#if MC >= 26.1
    //$$ @com.llamalad7.mixinextras.injector.ModifyExpressionValue(
    //$$         method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
    //#if MC >= 26.4
    //$$         at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;isSourceOfType(Lnet/minecraft/world/level/material/Fluid;)Z")
    //#else
    //$$         at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;is(Ljava/lang/Object;)Z")
    //#endif
    //$$ )
    //$$ private boolean ff$freeze(boolean original, @com.llamalad7.mixinextras.sugar.Local(name = "fluidState") FluidState fluidState) {
    //$$     if (!original
    //$$             && fluidState != null
    //$$             && FlowingFluids.config.enableMod
    //$$             && FlowingFluids.config.isWaterAllowed()
    //$$             && FFFluidUtils.isFlowingWater(fluidState)
    //$$             && fluidState.getAmount() >= FlowingFluids.config.minWaterLevelForIce) {
    //$$         return true; // force it to see water so we can freeze
    //$$     }
    //$$     return original;
    //$$ }
    //#else
    @WrapOperation(
            method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;getType()Lnet/minecraft/world/level/material/Fluid;")
    )
    private Fluid ff$freeze(final FluidState instance, final Operation<Fluid> original) {
        if (instance != null
                && FlowingFluids.config.enableMod
                && FlowingFluids.config.isWaterAllowed()
                && FFFluidUtils.isFlowingWater(instance)
                && instance.getAmount() >= FlowingFluids.config.minWaterLevelForIce) {
            return Fluids.WATER; // force it to see water so we can freeze
        }
        return original.call(instance);
    }
    //#endif
}
