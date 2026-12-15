package traben.flowing_fluids.mixin.mixins;

//#if MC >= 26.1
//$$ import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
//$$ import com.llamalad7.mixinextras.sugar.Local;
//$$ import java.util.List;
//$$ import java.util.Map;
//#else
import com.google.common.collect.ImmutableSortedMap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.util.Pair;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
//#endif
//#if MC >= 12102 && MC < 26.1
import com.google.common.collect.ImmutableList;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.flowing_fluids.FFSharedNeighbours;
//#endif
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import traben.flowing_fluids.FFWaterlogging;

/**
 * Skips the dry states below the full water level of leveled waterloggable blocks as their state definitions are built,
 * they would mean nothing and only cost memory, see {@link FFWaterlogging#isPossible}.
 * <p>
 * Setting values that would lead to them gives the state they mean instead, see {@link MixinStateHolder}.
 */
@Mixin(StateDefinition.class)
public abstract class MixinStateDefinition {

    //#if MC >= 26.1
    //$$ @ModifyExpressionValue(method = "createMultiPropertyStates", at = @At(value = "INVOKE",
    //$$         target = "Lcom/google/common/collect/Lists;cartesianProduct(Ljava/util/List;)Ljava/util/List;", remap = false))
    //$$ private static List<List<Comparable<?>>> ff$skipImpossibleWaterlogStates(final List<List<Comparable<?>>> stateValues,
    //$$                                                                          @Local(argsOnly = true) final Map<String, Property<?>> propertiesByName) {
    //$$     return FFWaterlogging.withoutImpossibleStates(stateValues, propertiesByName);
    //$$ }
    //#else
    @Shadow
    @Final
    private ImmutableSortedMap<String, Property<?>> propertiesByName;

    /**
     * Filters the impossible combinations out of the property value combinations the definition builds a state for. From
     * 26.1 the combinations are a list instead, filtered in the same way.
     */
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Ljava/util/stream/Stream;forEach(Ljava/util/function/Consumer;)V", remap = false))
    private void ff$skipImpossibleWaterlogStates(final Stream<List<Pair<Property<?>, Comparable<?>>>> stateValues,
                                                 final Consumer<List<Pair<Property<?>, Comparable<?>>>> createState,
                                                 final Operation<Void> original) {
        original.call(FFWaterlogging.skipsImpossibleStates(propertiesByName)
                        ? stateValues.filter(FFWaterlogging::isPossible)
                        : stateValues,
                createState);
    }
    //#endif

    //#if MC >= 12102 && MC < 26.1
    @Shadow
    @Final
    private ImmutableList<?> states;

    /**
     * States that only differ in one property hold equal arrays of the states its values lead to, see FFSharedNeighbours.
     */
    @Inject(method = "<init>", at = @At("TAIL"))
    private void ff$shareNeighbourArrays(final CallbackInfo ci) {
        FFSharedNeighbours.share(states);
    }
    //#endif
}
