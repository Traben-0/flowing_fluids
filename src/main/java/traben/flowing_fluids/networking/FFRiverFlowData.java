package traben.flowing_fluids.networking;

import net.minecraft.network.FriendlyByteBuf;
import traben.flowing_fluids.FFRiverFlow;
//#if MC > 1.20.1
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;
import traben.flowing_fluids.FFFluidUtils;
//#endif

/**
 * Sends a chunk's river flow grid to the client, see {@link traben.flowing_fluids.FFRiverFlow}.
 *
 * @param late true if sent after the chunk itself, because it had to be computed first, so the client must re-mesh
 */
public record FFRiverFlowData(long chunkPos, byte[] grid, boolean late)
        //#if MC > 1.20.1
        implements CustomPacketPayload
        //#endif
{
    public static final String ID = "flowing_fluids:river_flow";

    /** Writes the chunk position, the late flag and then the grid, whose length is fixed. */
    public void write(final FriendlyByteBuf buf) {
        buf.writeLong(chunkPos);
        buf.writeBoolean(late);
        buf.writeBytes(grid);
    }

    /** Reads the packet {@link #write} wrote. */
    public static FFRiverFlowData read(final FriendlyByteBuf buf) {
        long pos = buf.readLong();
        boolean late = buf.readBoolean();
        byte[] grid = new byte[FFRiverFlow.GRID_BYTES];
        buf.readBytes(grid);
        return new FFRiverFlowData(pos, grid, late);
    }

    //#if MC > 1.20.1
    public static final Type<FFRiverFlowData> TYPE = new Type<>(FFFluidUtils.res(ID));

    public static final StreamCodec<FriendlyByteBuf, FFRiverFlowData> CODEC = StreamCodec.of(
            (buf, data) -> data.write(buf),
            FFRiverFlowData::read
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
    //#endif
}
