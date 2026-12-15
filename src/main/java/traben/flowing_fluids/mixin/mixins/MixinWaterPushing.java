package traben.flowing_fluids.mixin.mixins;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
//#if MC > 12100
import net.minecraft.world.entity.vehicle.AbstractBoat;
//#else
//$$ import net.minecraft.world.entity.vehicle.Boat;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import traben.flowing_fluids.FlowingFluids;

@Mixin(Entity.class)
public class MixinWaterPushing {

    //#if MC >= 26.1
    //$$ private static final String METHOD_NAME = "updateFluidInteraction";
    //#elseif FABRIC
    private static final String METHOD_NAME = "updateFluidHeightAndDoFluidPushing";
    //#elseif FORGE
    //$$ private static final String METHOD_NAME = "updateFluidHeightAndDoFluidPushing(Ljava/util/function/Predicate;)V";
    //#elseif NEOFORGE && MC >= 1.21.11
    //$$ private static final String METHOD_NAME = "updateFluidHeightAndDoFluidPushing(Z)V";
    //#else
    //$$ private static final String METHOD_NAME = "updateFluidHeightAndDoFluidPushing()V";
    //#endif

    /**
     * Whether the flow of fluids pushes this entity, by the settings for players, boats, items and other entities.
     * Unchanged when the entity isn't pushed anyway or the mod is disabled.
     */
    @ModifyExpressionValue(
            method = METHOD_NAME,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isPushedByFluid()Z"),
            // Sable (used by Create: Aeronautics) overwrites the target method and removes this INVOKE.
            // Allow the injection to silently no-op in that case rather than crashing the game.
            require = 0
    )
    private boolean ff$isPushed(final boolean original) {
        if (!original) return false;

        if (FlowingFluids.config.enableMod) {
            // if it doesn't anyway just take that
            Object entity = this;
            if (entity instanceof Player) return FlowingFluids.config.waterFlowAffectsPlayers;
            if (entity instanceof
                    //#if MC > 12100
                    AbstractBoat
                    //#else
                    //$$ Boat
                    //#endif
            ) return FlowingFluids.config.waterFlowAffectsBoats;
            if (entity instanceof ItemEntity) return FlowingFluids.config.waterFlowAffectsItems;

            return FlowingFluids.config.waterFlowAffectsEntities;
        }
        return true;
    }

    //#if FABRIC && MC < 26.1
    /**
     * Scales how hard flowing fluids push entities by the flowing_texture_speed setting, so the push matches how fast
     * the flowing texture appears to move. This is the method's motion scale argument, e.g. 0.014 for water, applied
     * after vanilla normalises the summed flow, so it is the only place the push strength can change for non players.
     * <p>
     * Other loaders and versions are handled by {@link MixinFluidPushScale}.
     */
    @ModifyVariable(method = METHOD_NAME, at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private double ff$scalePushByTextureSpeed(final double motionScale) {
        return motionScale * FlowingFluids.flowingTextureSpeed();
    }
    //#endif
}
