package traben.flowing_fluids.mixin.mixins;

//#if MC < 26.1
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Map;
//#endif
//#if MC >= 12102 && MC < 26.1
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import org.spongepowered.asm.mixin.Shadow;
import java.util.Arrays;
import java.util.List;
//#endif
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFSharedNeighbours;
import traben.flowing_fluids.FFStateSharingStats;
import traben.flowing_fluids.FFWaterlogging;

/**
 * Leveled waterloggable blocks have no dry states below the full water level, see {@link MixinStateDefinition}.
 * Setting a value that would lead to one gives the state it means instead, see {@link FFWaterlogging#possibleStateFor}.
 */
@Mixin(StateHolder.class)
public abstract class MixinStateHolder<O, S> implements FFSharedNeighbours.Holder {

    /**
     * Vanilla's own lookups already lead to the right states, they are built to (see below and
     * MixinStateDefinitionStateCollection), this is for mods that replace those lookups with their own, such as
     * FerriteCore, which would find no state and throw, or return null.
     */
    @SuppressWarnings("unchecked")
    @Inject(method = {"setValue", "trySetValue"}, at = @At("HEAD"), cancellable = true)
    private void ff$possibleWaterlogState(final Property<?> property, final Comparable<?> value, final CallbackInfoReturnable<S> cir) {
        if (property == FFWaterlogging.WATERLOG_LEVEL || property == BlockStateProperties.WATERLOGGED) {
            Object possible = FFWaterlogging.possibleStateFor((StateHolder<?, ?>) (Object) this, property, value);
            if (possible != null) cir.setReturnValue((S) possible);
        }
    }

    //#if MC < 26.1
    /**
     * Each state looks up the state every other value of each property leads to, those that would be impossible lead to
     * the state that change means, see FFWaterlogging.makePossible, also before 1.21.2 a missing one crashes the game.
     */
    @ModifyReturnValue(method = "makeNeighbourValues", at = @At("RETURN"))
    private Map<Property<?>, Comparable<?>> ff$possibleNeighbour(final Map<Property<?>, Comparable<?>> neighbour,
                                                                 @Local(argsOnly = true) final Property<?> changed) {
        FFWaterlogging.makePossible(neighbour, changed);
        return neighbour;
    }
    //#endif

    //#if MC >= 12102 && MC < 26.1
    @Shadow
    private Map<Property<?>, S[]> neighbours;

    /**
     * Each state holds, for each of its properties, an array of the states each value of it leads to, see FFSharedNeighbours.
     */
    @Override
    @SuppressWarnings("unchecked")
    public void ff$shareNeighbours(final Map<List<Object>, Object[]> shared) {
        // FerriteCore replaces the arrays with its own lookup
        if (!(neighbours instanceof Reference2ObjectArrayMap<Property<?>, S[]> arrays)) return;

        for (Property<?> property : arrays.keySet().toArray(new Property<?>[0])) {
            S[] own = arrays.get(property);
            Object[] same = shared.putIfAbsent(Arrays.asList((Object[]) own), own);
            if (same != null && same != own) {
                arrays.put(property, (S[]) same);
                FFStateSharingStats.SHARED_NEIGHBOUR_ARRAYS.incrementAndGet();
            }
        }
    }
    //#endif
}
