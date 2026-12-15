package traben.flowing_fluids.networking;

//#if MC > 12001
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.config.FFConfig;

/**
 * The packet that syncs the server's config to a client, from 1.20.2, wrapping the config sent. Each loader's subclass
 * supplies the codec. Before 1.20.2 the config is written straight to the packet's buffer.
 */
public abstract class FFConfigData implements CustomPacketPayload {
    public static final Type<FFConfigData> type = new Type<>(ResourceLocation.tryParse("flowing_fluids:sync"));
    public FFConfig delegate;

    public FFConfigData() {
        this(FlowingFluids.config);
    }

    public FFConfigData(FFConfig delegate) {
        this.delegate = delegate;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return type;
    }

    public boolean isValid() {
        return delegate != null;
    }


    /** Writes the config, see {@link FFConfig#encodeToByteBuffer}, or nothing if there is none. */
    public void write(FriendlyByteBuf buf) {
        if (delegate != null)
            delegate.encodeToByteBuffer(buf);
    }
}
//#endif
