package traben.flowing_fluids.mixin.mixins;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.flowing_fluids.FFRiverFlow;
import traben.flowing_fluids.FlowingFluids;

/**
 * Item entities have almost no horizontal drag in water, so the river current's steady push accelerates them to
 * roughly 9 blocks a second. This adds extra horizontal drag while an item is in a river current, so it drifts along
 * at a gentle pace instead.
 */
@Mixin(ItemEntity.class)
public abstract class MixinItemEntityRiverDrag extends Entity {

    @SuppressWarnings("DataFlowIssue")
    public MixinItemEntityRiverDrag() {
        super(null, null);
    }

    /**
     * Removes the river_current_item_drag fraction of horizontal speed each tick. With vanilla's ~0.97 water drag and
     * 0.014 push, the default 0.15 settles at about 0.08 blocks a tick, ~1.6 blocks a second, before
     * flowing_texture_speed scaling.
     */
    @Inject(method = "tick", at = @At("TAIL"))
    private void ff$riverDrag(final CallbackInfo ci) {
        if (FlowingFluids.config.riverFlowItemDrag <= 0
                || !FlowingFluids.config.enableMod
                || !FlowingFluids.config.riverFlowPushesEntities
                || !FlowingFluids.config.waterFlowAffectsItems
                || !isInWater()) return;

        var level = level();
        var pos = blockPosition();
        var state = level.getFluidState(pos);
        if (state.isEmpty()) {
            // floating items can sit just above the water's top block
            pos = pos.below();
            state = level.getFluidState(pos);
        }
        if (FFRiverFlow.flowAt(level, pos, state) == null) return;

        double keep = 1 - Math.min(FlowingFluids.config.riverFlowItemDrag, 1);
        var motion = getDeltaMovement();
        setDeltaMovement(motion.x * keep, motion.y, motion.z * keep);
    }
}
