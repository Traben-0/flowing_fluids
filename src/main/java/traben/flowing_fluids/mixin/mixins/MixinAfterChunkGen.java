package traben.flowing_fluids.mixin.mixins;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.flowing_fluids.FFRiverFlow;
import traben.flowing_fluids.FFWorldGenWriteTracker;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.PlugTimer;
import traben.flowing_fluids.PlugWaterFeature;

/** Hooks the world gen feature step, where fluids are placed, for fluid plugging and to precompute river currents. */
@Mixin(ChunkGenerator.class)
public abstract class MixinAfterChunkGen  {

    /** Starts recording the feature step's writes into neighbouring chunks, and its timing if the plug timer is on. */
    @Inject(method = "applyBiomeDecoration", at = @At(value = "HEAD"))
    private void ff$preGen(final WorldGenLevel worldGenLevel, final ChunkAccess chunkAccess, final StructureManager structureManager, final CallbackInfo ci) {
        if (worldGenLevel instanceof FFWorldGenWriteTracker tracker) {
            // drop anything recorded before the feature step, it is not ours to check
            tracker.ff$takeRecordedWrites();
            if (PlugTimer.enabled) tracker.ff$setFeatureStartNanos(System.nanoTime());
        }
    }

    /**
     * After the chunk's features are placed: computes its river current on this world gen thread, so it is usually ready
     * when the chunk is sent, then plugs the fluid sources in the chunk that could flow away, and those the features
     * placed into neighbouring chunks, so freshly generated terrain doesn't start flowing all at once.
     */
    @Inject(method = "applyBiomeDecoration", at = @At(value = "TAIL"))
    private void ff$postGen(final WorldGenLevel worldGenLevel, final ChunkAccess chunkAccess, final StructureManager structureManager, final CallbackInfo ci) {
        FFWorldGenWriteTracker tracker = worldGenLevel instanceof FFWorldGenWriteTracker t ? t : null;
        LongArrayList writes = tracker == null ? null : tracker.ff$takeRecordedWrites();

        if (FlowingFluids.config.enableMod) {
            // work out the river current here on the world gen thread, so it is ready by the time the chunk is sent
            try {
                var pos = chunkAccess.getPos();
                FFRiverFlow.precompute(worldGenLevel.getLevel(), FFRiverFlow.chunkX(pos), FFRiverFlow.chunkZ(pos));
            } catch (Exception e) {
                FlowingFluids.error("Failed to precompute river flow data: " + e);
            }
        }

        if (!FlowingFluids.config.enableMod || !FlowingFluids.config.encloseAllFluidOnWorldGen) return;

        boolean timing = PlugTimer.enabled;
        long start = timing ? System.nanoTime() : 0;

        PlugWaterFeature.processChunk(worldGenLevel, chunkAccess.getPos(), chunkAccess);
        if (writes != null) {
            PlugWaterFeature.processRecordedWrites(worldGenLevel, chunkAccess, writes);
        }

        if (timing) {
            long end = System.nanoTime();
            PlugTimer.plugNanos.add(end - start);
            PlugTimer.chunks.increment();
            if (writes != null) PlugTimer.recordedWrites.add(writes.size());
            long featureStart = tracker == null ? 0 : tracker.ff$getFeatureStartNanos();
            if (featureStart != 0) PlugTimer.featureNanos.add(start - featureStart);
        }
    }
}
