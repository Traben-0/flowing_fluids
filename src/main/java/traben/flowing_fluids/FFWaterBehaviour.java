package traben.flowing_fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Water's settings, and the random tick interactions that add or remove water from the world, for water and the fluids
 * that behave as water, see {@link FFFluidUtils#isWaterLike}. Water's own come from MixinWaterFluid, those of
 * TerraFirmaCraft's salt and spring water, which aren't water's class, from MixinTFCMixingFluid.
 */
public final class FFWaterBehaviour {

    private FFWaterBehaviour() {}

    /**
     * Random tick interactions of water, after the random settling in MixinFlowingFluid. Partial water tries, in order,
     * stopping at the first that applies: infinite biome refilling or sea level draining, rain refilling, nether
     * evaporation and evaporation of puddles. Full water only tries rain refilling, which may add a layer above it.
     * Skipped for the Twilight Forest portal, which presents itself as 1 level of water.
     */
    public static void randomTick(final FlowingFluid fluid, final Level level, final BlockPos blockPos, final FluidState fluidState) {
        if (fluidState.isEmpty()
                || !FlowingFluids.config.enableMod
                || !FlowingFluids.config.isFluidAllowed(fluidState)) return;

        if (FlowingFluids.config.dontTickAtLocation(blockPos, level)) return; // do not calculate

        int amount = fluidState.getAmount();

        // Twilight forest presents its fluid state as water at level 1
        if (FlowingFluids.TWILIGHT_FOREST
                && amount == 1
                && "twilightforest:twilight_portal".equals(
                    //#if MC > 1.20.1
                    BuiltInRegistries.BLOCK.wrapAsHolder(level.getBlockState(blockPos).getBlock()).getRegisteredName()
                    //#else
                    //$$ BuiltInRegistries.BLOCK.getKey(level.getBlockState(blockPos).getBlock()).toString()
                    //#endif
        )) return;

        final int seaLevel = FFFluidUtils.seaLevel(level);
        final int y = blockPos.getY();

        boolean isWithinInfBiomeHeights = FFFluidUtils.isWithinInfiniteBiomeHeights(seaLevel, y);

        if (amount < 8) {
            // the biome lookup is fairly expensive, so it is done once and shared by every check below
            final Holder<Biome> biome = level.getBiome(blockPos);
            boolean isInfBiome = FFFluidUtils.matchInfiniteBiomes(biome);
            boolean hasSkyLight = level.getBrightness(LightLayer.SKY, blockPos) > 0; // is close enough to sky/atmosphere access

            if (tryBiomeFillOrDrain(fluid, level, blockPos, seaLevel, amount, level.random.nextFloat(), isInfBiome, isWithinInfBiomeHeights, hasSkyLight)) {
                if (FlowingFluids.config.printRandomTicks)
                    FlowingFluids.info("--- Water was filled by biome at "+blockPos+". Chance: "+ FlowingFluids.config.oceanRiverSwampRefillChance);
                return;
            }
            if (tryRainFill(fluid, level, blockPos, level.random.nextFloat(), biome, isInfBiome, isWithinInfBiomeHeights)) {
                if (FlowingFluids.config.printRandomTicks)
                    FlowingFluids.info("--- Water was filled by rain at "+blockPos+". Chance: "+ FlowingFluids.config.rainRefillChance);
                return;
            }
            if (tryEvaporateNether(fluid, level, blockPos, amount, level.random.nextFloat(), biome)) {
                if (FlowingFluids.config.printRandomTicks)
                    FlowingFluids.info("--- Water was evaporated via Nether at "+blockPos+". Chance: "+ FlowingFluids.config.evaporationChanceV2);
                return;
            }
            if (tryEvaporate(fluid, level, blockPos, seaLevel, amount, level.random.nextFloat(), isInfBiome, hasSkyLight)) {
                if (FlowingFluids.config.printRandomTicks)
                    FlowingFluids.info("--- Water was evaporated - non Nether at "+blockPos+". Chance: "+ FlowingFluids.config.evaporationChanceV2);
            }
        } else {
            // full blocks (the vast majority, e.g. oceans) only need the biome if the cheap rain checks pass first
            if (tryRainFill(fluid, level, blockPos, level.random.nextFloat(), null, false, isWithinInfBiomeHeights)) {
                if (FlowingFluids.config.printRandomTicks)
                    FlowingFluids.info("--- Water was filled by rain at "+blockPos+". Chance: "+ FlowingFluids.config.rainRefillChance);
                // return;
            }
        }
    }

    /**
     * @param biome the biome at the position, or null to look it up (and then also derive isInfBiome) only if needed
     * @param isInfBiome only used when biome is not null
     */
    private static boolean tryRainFill(final FlowingFluid fluid, final Level level, final BlockPos blockPos, float chance, @Nullable Holder<Biome> biome, boolean isInfBiome, boolean isWithinInfBiomeHeights) {
        //this evaporation limit is critical!!!! otherwise the water fills endlessly
        if (chance < Math.min(FlowingFluids.config.rainRefillChance, FlowingFluids.config.evaporationChanceV2 / 3)
                && level.isRaining()
                && level.canSeeSky(blockPos.above())
        ) {
            if (biome == null) {
                biome = level.getBiome(blockPos);
                // only needed when within the heights, as the check below short circuits otherwise
                isInfBiome = isWithinInfBiomeHeights && FFFluidUtils.matchInfiniteBiomes(biome);
            }
            if (isInfBiome && isWithinInfBiomeHeights) return false; // very important with fill up behaviour
            if (biome.is(BiomeTags.HAS_VILLAGE_DESERT)) return false;

            int amount = level.isThundering() ? 2 : 1;
            var result = FFFluidUtils.placeConnectedFluidAmountAndPlaceAction(
                        level, blockPos, amount, fluid, 40, FlowingFluids.config.rainFillsWaterHigherV2, false);
            if (result.first() != amount) {
                result.second().run();
                return true;
            }
        }
        return false;
    }

    /**
     * Infinite biomes, with sky access: partial water at sea level resting on full water drains 2 levels, so the surface
     * stays at sea level, with any of the infinite biome or rain chances. Partial water below it refills 2 levels.
     *
     * @return true if the water changed
     */
    private static boolean tryBiomeFillOrDrain(final FlowingFluid fluid, final Level level, final BlockPos blockPos, final int seaLevel, int amount, float chance, boolean isInfBiome, boolean isWithinInfBiomeHeights, boolean hasSkyLight) {
        if (seaLevel == blockPos.getY()) {
            // use either infinite biome setting to trigger this draining
            if (chance < FlowingFluids.config.infiniteWaterBiomeNonConsumeChance
                    || chance < FlowingFluids.config.oceanRiverSwampRefillChance
                    || (level.isRaining() && chance < FlowingFluids.config.rainRefillChance) // or rain chance
            ) {
                // if in ocean or river and just above sea level
                var below = level.getFluidState(blockPos.below());
                if (below.getAmount() == 8
                        && FFFluidUtils.isWaterLike(below.getType())
                        && hasSkyLight
                        && isInfBiome) {

                    FFFluidUtils.setFluidAmountInPlace(level, blockPos, fluid, amount - 2);
                    return true;
                }
            }
        } else if (isWithinInfBiomeHeights) {
            if (amount < 8 && chance < FlowingFluids.config.oceanRiverSwampRefillChance) {
                // if in ocean or river and below sea level
                if (isInfBiome && hasSkyLight) {
                    // fill
                    FFFluidUtils.setFluidAmountInPlace(level, blockPos, fluid, amount + 2);
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Evaporates the water entirely if it is a puddle of at most the drop off with no fluid below, or if it is left at sea
     * level, on full water and open to the sky, outside an infinite biome, e.g. at the edge of an ocean.
     *
     * @return true if the water evaporated
     */
    private static boolean tryEvaporate(final FlowingFluid fluid, final Level level, final BlockPos blockPos, final int seaLevel, int amount, float chance, boolean isInfBiome, boolean hasSkyLight) {
        if (chance < FlowingFluids.config.evaporationChanceV2) {
            var below = level.getFluidState(blockPos.below());
            // evaporate over time if not raining
            if ((amount <= ((FFFlowingFluid) fluid).ff$getDropOff(level) && below.isEmpty())
                    // handles water that gets stuck above sea level water on the edges of infinite biomes
                    // must be sitting on full water, otherwise water resting on the ground at sea level would vanish
                    || (hasSkyLight && !isInfBiome && seaLevel == blockPos.getY()
                        && below.getAmount() == 8 && FFFluidUtils.isWaterLike(below.getType()))
            ) {
                FFFluidUtils.setFluidAmountInPlace(level, blockPos, fluid, 0);
                return true;
            }
        }
        return false;
    }

    /**
     * Water in nether biomes loses 3 levels, a single level evaporates entirely.
     *
     * @return true if the water evaporated
     */
    private static boolean tryEvaporateNether(final FlowingFluid fluid, final Level level, final BlockPos blockPos, int amount, float chance, final Holder<Biome> biome) {

        if (chance < FlowingFluids.config.evaporationNetherChance) {
            // evaporate always if nether
            if (biome.is(BiomeTags.IS_NETHER)) {
                if (amount == 1) {
                    FFFluidUtils.setFluidAmountInPlace(level, blockPos, fluid, 0);
                } else {
                    FFFluidUtils.setFluidAmountInPlace(level, blockPos, fluid, amount - 3);
                }
                return true;
            }
        }
        return false;
    }

    /** @return the configured slope search distance for water, or {@code original} if the mod doesn't handle the fluid */
    public static int slopeFindDistance(final Fluid fluid, final int original) {
        if (FlowingFluids.config.enableMod && FlowingFluids.config.isFluidAllowed(fluid)) {
            return FFFluidUtils.clamp(FlowingFluids.config.waterFlowDistance, 1, 8);
        }
        return original;
    }

    /**
     * @return the configured tick delay for water, minus a random spread when auto performance sets one, or
     * {@code original} if the mod doesn't handle the fluid
     */
    public static int tickDelay(final Fluid fluid, final int original) {
        if (FlowingFluids.config.enableMod && FlowingFluids.config.isFluidAllowed(fluid)) {

            int value = FFFluidUtils.clamp(FlowingFluids.config.waterTickDelay, 1, 255);

            if (FlowingFluids.config.tickDelaySpread > 0) {
                // randomly vary the tick delay a bit to spread out the updates, this will sadly affect flow behaviour
                // somewhat but is necessary to avoid extreme lag spikes
                // kept at 1 or more, like the configured delay, for spreads larger than the delay
                value = Math.max(1, value - ThreadLocalRandom.current().nextInt(FlowingFluids.config.tickDelaySpread + 1));
            }
            return value;
        }
        return original;
    }
}
