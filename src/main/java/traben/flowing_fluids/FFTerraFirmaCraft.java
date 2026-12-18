package traben.flowing_fluids;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import traben.flowing_fluids.config.FFConfig;

import java.util.List;

//#if TFC
//$$ import net.dries007.tfc.common.fluids.MixingFluid;
//$$ import net.dries007.tfc.common.fluids.TFCFluids;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.level.LevelReader;
//$$ import net.minecraft.world.level.material.Fluid;
//$$ import net.minecraft.world.level.material.FluidState;
//$$ import org.jetbrains.annotations.Nullable;
//#endif

/**
 * Compatibility with TerraFirmaCraft, which is only built for Forge 1.20.1 and NeoForge 1.21.1, used while it is loaded
 * and enabled, see {@link #active}. Issues #14, #128, #129 and #161.
 * <ul>
 *     <li>Its water like fluids, salt and spring water and its brine, dyes, oils, alcohols and so on, override the fluid
 *     tick the mod replaces, see MixinTFCMixingFluid.</li>
 *     <li>Its fluids answer whether they are the same as another fluid differently each way, see
 *     {@link FFFluidUtils#isSame}. From 1.21 its salt and spring water count as the same as water, before that they
 *     are in the {@code minecraft:water} tag, either way they behave as water, see {@link FFFluidUtils#isWaterLike}.</li>
 *     <li>Its rivers hold river water, which is always a full block, with a current. Partial amounts of it are plain
 *     flowing water, as it has no levels, but full water next to river water takes on its current,
 *     as TerraFirmaCraft does when water fills in next to a river, so rivers keep flowing, and
 *     keep turning its water wheels, once the mod has moved their water.</li>
 * </ul>
 */
public final class FFTerraFirmaCraft {

    private FFTerraFirmaCraft() {}

    private static final List<TagKey<Biome>> INFINITE_BIOME_TAGS = List.of(
            TagKey.create(Registries.BIOME, FFFluidUtils.res("tfc", "is_ocean")),
            TagKey.create(Registries.BIOME, FFFluidUtils.res("tfc", "is_river")),
            // from 1.21, its swamp
            TagKey.create(Registries.BIOME, FFFluidUtils.res("tfc", "is_salt_marsh")));

    // its beach, already in is_ocean from 1.21
    private static final ResourceKey<Biome> SHORE = ResourceKey.create(Registries.BIOME, FFFluidUtils.res("tfc", "shore"));

    /**
     * Whether TerraFirmaCraft is loaded and its compatibility is enabled, see {@link FFConfig#tfc_enableCompat}. Every
     * interaction with it checks this, so with it off TerraFirmaCraft's fluids and biomes behave as they did without
     * any compatibility.
     */
    public static boolean active() {
        return FlowingFluids.TERRAFIRMACRAFT && FlowingFluids.config.tfc_enableCompat;
    }

    /** Whether the biome is one of TerraFirmaCraft's oceans, rivers, shores or salt marshes, which are infinite water biomes. */
    static boolean isInfiniteBiome(Holder<Biome> biome) {
        for (TagKey<Biome> tag : INFINITE_BIOME_TAGS) {
            if (biome.is(tag)) return true;
        }
        return biome.is(SHORE);
    }

    //#if TFC
    //$$ /**
    //$$  * The state of a full block of the fluid at a position. Water becomes river water when river water flows next to
    //$$  * it, with their current blended, as TerraFirmaCraft's river water does when it spreads. Without a current around
    //$$  * it, it stays water.
    //$$  *
    //$$  * @return the state, or null if the fluid isn't water
    //$$  */
    //$$ static @Nullable FluidState fullStateAt(LevelReader level, BlockPos pos, Fluid fluid) {
    //$$     if (!FFFluidUtils.isWater(fluid)) return null;
    //$$     return TFCFluids.RIVER_WATER.get().getSource(level, pos, false);
    //$$ }
    //$$
    //$$ /** @return whether the fluid is one of TerraFirmaCraft's water like fluids, see MixinTFCMixingFluid */
    //$$ public static boolean isMixingFluid(Fluid fluid) {
    //$$     return fluid instanceof MixingFluid;
    //$$ }
    //#endif
}
