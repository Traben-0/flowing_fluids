package traben.flowing_fluids.mixin.mixins;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFWaterlogging;

import java.util.Map;

/**
 * Adds the waterlog level property to every block using the vanilla waterlogged property, just before its state
 * definition is built.
 * <p>
 * This runs at the head of {@code create} rather than after {@code Block#createBlockStateDefinition}, because some mods
 * add {@code waterlogged} to other mods' and vanilla blocks at the head of {@code create} too, e.g. Just Redstone
 * Waterlog. The high priority makes this callback run after theirs (injections at the same point run in the order
 * their mixins apply, lowest priority first), so it sees every property the block ends up with.
 */
@Mixin(value = StateDefinition.Builder.class, priority = 2000)
public abstract class MixinStateDefinitionBuilder {

    @Shadow @Final private Object owner;

    @Shadow @Final private Map<String, Property<?>> properties;

    /** Adds the waterlog level property if this builder is for a block with the waterlogged property, see the class description. */
    @SuppressWarnings("unchecked")
    @Inject(method = "create", at = @At("HEAD"))
    private void ff$addWaterlogLevel(final CallbackInfoReturnable<?> cir) {
        // the builder is also used for fluid state definitions
        if (owner instanceof Block) {
            FFWaterlogging.addLevelPropertyIfWaterloggable(properties,
                    (StateDefinition.Builder<Block, BlockState>) (Object) this);
        }
    }
}
