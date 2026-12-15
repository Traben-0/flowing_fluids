package traben.flowing_fluids.mixin.mixins;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.nbt.NbtUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import traben.flowing_fluids.FFWaterlogging;

import java.util.Set;

@Mixin(NbtUtils.class)
public abstract class MixinNbtUtils {

    /**
     * Block states saved by 2.0.x could be dry below the full water level, which no longer exist. Setting the level
     * before waterlogged reads them as the dry state they were, as the block state codecs do, see
     * FFWaterlogging.possibleStateFor. The tag's own order would set waterlogged first and fill them with water instead.
     */
    @ModifyExpressionValue(method = "readBlockState", at = @At(value = "INVOKE",
            //#if MC >= 12105
            target = "Lnet/minecraft/nbt/CompoundTag;keySet()Ljava/util/Set;"
            //#else
            //$$ target = "Lnet/minecraft/nbt/CompoundTag;getAllKeys()Ljava/util/Set;"
            //#endif
    ))
    private static Set<String> ff$readWaterlogLevelFirst(final Set<String> propertyNames) {
        return FFWaterlogging.inNameOrderIfLeveled(propertyNames);
    }
}
