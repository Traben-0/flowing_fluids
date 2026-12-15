package traben.flowing_fluids.networking;
//#if MC > 12001 && FABRIC
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.NotNull;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.config.FFConfig;

/** The Fabric config sync packet, decoded as it is received. */
public class FFConfigDataFabric extends FFConfigData {
    public static final StreamCodec<FriendlyByteBuf, FFConfigData> CODEC = new StreamCodec<FriendlyByteBuf, FFConfigData>() {
        @Override
        public @NotNull FFConfigData decode(final @NotNull FriendlyByteBuf buf) {
            var data = FFConfigDataFabric.read(buf);
            if (data.isValid()) {
                return data;
            }
            throw new RuntimeException("[Flowing Fluids] - Invalid Server Config data received");
        }

        @Override
        public void encode(final FriendlyByteBuf buf, final FFConfigData value) {
            value.write(buf);
        }
    };

    public FFConfigDataFabric() {
        super();
    }

    public FFConfigDataFabric(FFConfig delegate) {
        super(delegate);
    }

    /**
     * Decodes a config packet. On the client a decoding failure is logged before it is rethrown, which disconnects
     * from the server.
     */
    public static FFConfigData read(final FriendlyByteBuf buffer) {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            try {
                FlowingFluids.info("- Server Config packet received");
                return new FFConfigDataFabric(new FFConfig(buffer));
            } catch (Exception e) {
                FlowingFluids.error("- Server Config packet decoding failed because:\n" + e);
                throw e;//crash
            }
        } else {
            return new FFConfigDataFabric(new FFConfig(buffer));
        }
    }
}
//#endif
