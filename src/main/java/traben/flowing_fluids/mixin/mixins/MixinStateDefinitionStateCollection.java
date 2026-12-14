package traben.flowing_fluids.mixin.mixins;

//#if MC >= 26.1
//$$ import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
//$$ import com.llamalad7.mixinextras.sugar.Local;
//$$ import net.minecraft.world.level.block.state.properties.Property;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import traben.flowing_fluids.FFWaterlogging;
//$$ import java.util.List;
//$$ import java.util.Map;
//#else
import traben.flowing_fluids.mixin.CancelTarget;
//#endif
import org.spongepowered.asm.mixin.Mixin;

/**
 * From 26.1 each state looks up the state every other value of each property leads to through this collection, which
 * crashes when one is missing. Those that would be the impossible dry states below the full water level lead to the state
 * that change means, see {@link MixinStateDefinition} and {@link MixinStateHolder}.
 */
//#if MC >= 26.1
//$$ @Mixin(targets = "net.minecraft.world.level.block.state.StateDefinition$StateCollection")
//#else
@Mixin(CancelTarget.class)
//#endif
public abstract class MixinStateDefinitionStateCollection {

    //#if MC >= 26.1
    //$$ @Shadow @Final private Map<List<Comparable<?>>, Object> statesByValues;
    //$$
    //$$ @ModifyExpressionValue(method = "computeStatesForPivot", at = @At(value = "INVOKE",
    //$$         target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;", remap = false))
    //$$ private Object ff$possibleNeighbour(final Object neighbour,
    //$$                                     @Local(argsOnly = true) final List<Comparable<?>> values,
    //$$                                     @Local(argsOnly = true) final Property<?> pivot) {
    //$$     return neighbour != null ? neighbour : FFWaterlogging.possibleNeighbour(statesByValues, values, pivot);
    //$$ }
    //#endif
}
