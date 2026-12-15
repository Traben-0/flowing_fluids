package traben.flowing_fluids.mixin.mixins;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.flowing_fluids.FlowingFluids;
//#if MC > 12001
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
//#else
//$$ import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
//$$ import net.minecraft.server.level.ChunkMap;
//$$ import org.apache.commons.lang3.mutable.MutableObject;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Shadow;
//#endif

/**
 * Sends a chunk's river flow data just before the chunk itself, so the client has it when it first meshes the chunk.
 */
//#if MC > 1.20.1
@Mixin(PlayerChunkSender.class)
//#else
//$$ @Mixin(ChunkMap.class)
//#endif
public abstract class MixinPlayerChunkSender {

    //#if MC > 1.20.1
    @Inject(method = "sendChunk", at = @At("HEAD"))
    private static void ff$sendRiverFlow(final ServerGamePacketListenerImpl listener, final ServerLevel level, final LevelChunk chunk, final CallbackInfo ci) {
        ff$send(listener.player, level, chunk);
    }
    //#else
    //$$ @Shadow @Final ServerLevel level;
    //$$
    //$$ @Inject(method = "playerLoadedChunk", at = @At("HEAD"))
    //$$ private void ff$sendRiverFlow(final ServerPlayer player, final MutableObject<ClientboundLevelChunkWithLightPacket> packet, final LevelChunk chunk, final CallbackInfo ci) {
    //$$     ff$send(player, level, chunk);
    //$$ }
    //#endif

    /** Sends the chunk's river flow data to the player, logging rather than throwing, so a failure never blocks a chunk. */
    @Unique
    private static void ff$send(final ServerPlayer player, final ServerLevel level, final LevelChunk chunk) {
        try {
            FlowingFluids.sendRiverFlowToClient(player, level, chunk.getPos(), false);
        } catch (Exception e) {
            FlowingFluids.error("Failed to send river flow data: " + e);
        }
    }
}
