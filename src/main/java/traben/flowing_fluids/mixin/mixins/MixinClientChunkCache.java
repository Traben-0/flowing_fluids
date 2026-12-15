package traben.flowing_fluids.mixin.mixins;

import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.flowing_fluids.FFRiverFlowClient;

/** Forgets a chunk's river flow data when the client unloads the chunk. */
@Mixin(ClientChunkCache.class)
public abstract class MixinClientChunkCache {

    @Inject(method = "drop", at = @At("HEAD"))
    //#if MC > 12001
    private void ff$dropRiverFlow(final ChunkPos pos, final CallbackInfo ci) {
        FFRiverFlowClient.drop(pos);
    }
    //#else
    //$$ private void ff$dropRiverFlow(final int x, final int z, final CallbackInfo ci) {
    //$$     FFRiverFlowClient.drop(new ChunkPos(x, z));
    //$$ }
    //#endif
}
