package traben.flowing_fluids.mixin.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import traben.flowing_fluids.FFFluidUtils;
import traben.flowing_fluids.FFWaterlogging;
import traben.flowing_fluids.FlowingFluids;

@Mixin(BlockItem.class)
public abstract class MixinBlockItem {

    /**
     * Vanilla only waterlogs placed blocks inside source water, placing them into partial water would otherwise delete
     * that water, so waterlog them with the partial amount instead.
     */
    @WrapOperation(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BlockItem;getPlacementState(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState ff$waterlogInPartialWater(final BlockItem instance, final BlockPlaceContext context, final Operation<BlockState> original) {
        BlockState state = original.call(instance, context);
        if (state == null
                || !FFWaterlogging.isLeveled(state)
                || !FlowingFluids.config.enableMod
                || !FlowingFluids.config.isWaterAllowed()) return state;

        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        FluidState fluidState = level.getFluidState(pos);
        int amount = fluidState.getAmount();
        if (amount > 0 && amount < FFWaterlogging.FULL
                && FFFluidUtils.isSame(fluidState.getType(), Fluids.WATER)
                && FFWaterlogging.canHold(state, level, pos, Fluids.WATER)) {
            return FFWaterlogging.withAmount(state, amount);
        }
        return state;
    }
}
