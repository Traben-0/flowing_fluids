package traben.flowing_fluids.mixin.mixins;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import traben.flowing_fluids.FFWorldGenWriteTracker;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.PlugWaterFeature;

@Mixin(WorldGenRegion.class)
public abstract class MixinWorldGenRegion implements FFWorldGenWriteTracker {

    @Shadow
    public abstract ChunkPos getCenter();

    @Unique
    private @Nullable LongArrayList ff$recordedWrites = null;

    @Unique
    private long ff$featureStartNanos = 0;

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"))
    private void ff$recordWrite(final BlockPos pos, final BlockState state, final int flags, final int recursionLeft, final CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()
                || !FlowingFluids.config.enableMod
                || !FlowingFluids.config.encloseAllFluidOnWorldGen
                || !PlugWaterFeature.couldOpenLeak(state)) return;

        // the centre chunk is fully scanned after the feature step, so only writes into neighbours are needed
        ChunkPos centre = getCenter();
        if (SectionPos.blockToSectionCoord(pos.getX()) == SectionPos.blockToSectionCoord(centre.getMinBlockX())
                && SectionPos.blockToSectionCoord(pos.getZ()) == SectionPos.blockToSectionCoord(centre.getMinBlockZ())) return;

        if (ff$recordedWrites == null) ff$recordedWrites = new LongArrayList();
        ff$recordedWrites.add(pos.asLong());
    }

    @Override
    public @Nullable LongArrayList ff$takeRecordedWrites() {
        LongArrayList writes = ff$recordedWrites;
        ff$recordedWrites = null;
        return writes;
    }

    @Override
    public void ff$setFeatureStartNanos(final long nanos) {
        ff$featureStartNanos = nanos;
    }

    @Override
    public long ff$getFeatureStartNanos() {
        return ff$featureStartNanos;
    }
}
