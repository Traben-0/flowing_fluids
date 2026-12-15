package traben.flowing_fluids.networking;

//#if FORGE
//$$ import net.minecraft.network.FriendlyByteBuf;
//$$ import net.minecraftforge.api.distmarker.Dist;
//$$ import net.minecraftforge.fml.loading.FMLEnvironment;
//$$
    //#if MC > 12001
    //$$ import net.minecraftforge.event.network.CustomPayloadEvent;
    //$$ import net.minecraftforge.network.ChannelBuilder;
    //$$ import net.minecraftforge.network.SimpleChannel;
    //#else
    //$$ import net.minecraftforge.network.simple.SimpleChannel;
    //$$ import net.minecraftforge.network.NetworkEvent;
    //$$ import net.minecraftforge.network.NetworkRegistry;
    //$$ import traben.flowing_fluids.FFFluidUtils;
    //$$ import traben.flowing_fluids.config.FFConfig;
    //$$ import java.util.function.Supplier;
    //#endif
//$$
//$$ import traben.flowing_fluids.FlowingFluids;
//$$ import traben.flowing_fluids.config.FFConfig;
//$$
//$$ public class ForgePacketHandler {
//$$     // Forge refuses clients whose channel version differs, such as older versions of the mod with other block states
//$$     private static final int PROTOCOL_VERSION = FFConfig.PROTOCOL_VERSION;
//$$
//$$     public static final SimpleChannel INSTANCE =
        //#if MC > 12001
        //$$     ChannelBuilder
        //$$     .named(FlowingFluids.MOD_ID + "_channel")
        //$$     .networkProtocolVersion(PROTOCOL_VERSION)
        //$$     .simpleChannel();
        //#else
        //$$     NetworkRegistry.newSimpleChannel(
        //$$         FFFluidUtils.res(FlowingFluids.MOD_ID, "channel"),
        //$$         () -> String.valueOf(PROTOCOL_VERSION),
        //$$             String.valueOf(PROTOCOL_VERSION)::equals,
        //$$             String.valueOf(PROTOCOL_VERSION)::equals
        //$$     );
        //#endif
//$$
//$$
//$$     public static void init() {
        //#if MC > 12001
        //$$     INSTANCE.messageBuilder(FFConfigPacket.class)
        //$$         .encoder(FFConfigPacket::encoder)
        //$$         .decoder(FFConfigPacket::decoder)
        //$$         .consumerMainThread(FFConfigPacket::messageConsumer)
        //$$         .add();
        //$$     INSTANCE.messageBuilder(FFRiverFlowData.class)
        //$$         .encoder(FFRiverFlowData::write)
        //$$         .decoder(FFRiverFlowData::read)
        //$$         .consumerMainThread((data, ctx) -> {
        //$$             traben.flowing_fluids.FFRiverFlowClient.receive(data.chunkPos(), data.grid(), data.late());
        //$$             ctx.setPacketHandled(true);
        //$$         })
        //$$         .add();
        //#else
        //$$ INSTANCE.registerMessage(0,
        //$$         FFConfigPacket.class,
        //$$         FFConfigPacket::encoder,
        //$$         FFConfigPacket::decoder,
        //$$         FFConfigPacket::messageConsumer);
        //$$ INSTANCE.registerMessage(1,
        //$$         FFRiverFlowData.class,
        //$$         FFRiverFlowData::write,
        //$$         FFRiverFlowData::read,
        //$$         (data, ctx) -> {
        //$$             ctx.get().enqueueWork(() ->
        //$$                     traben.flowing_fluids.FFRiverFlowClient.receive(data.chunkPos(), data.grid(), data.late()));
        //$$             ctx.get().setPacketHandled(true);
        //$$         });
        //#endif
//$$     }
//$$
//$$
//$$
//$$     public static class FFConfigPacket extends FFConfig {
//$$         private transient boolean is_valid;
//$$
//$$         public FFConfigPacket() {
//$$         }
//$$
//$$         public FFConfigPacket(FriendlyByteBuf buffer) {
//$$             super(buffer);
//$$         }
//$$
//$$         public static FFConfigPacket decoder(FriendlyByteBuf buffer) {
//$$             // Create packet from buffer data
//$$             //create server config
//$$             FFConfigPacket packet;
//$$             if (FMLEnvironment.dist == Dist.CLIENT) {
//$$                 try {
//$$                     FlowingFluids.info("- Server Config packet received");
//$$                     packet = new FFConfigPacket(buffer);
//$$                     packet.is_valid = true;
//$$                 } catch (Exception e) {
//$$                     FlowingFluids.error("- Server Config packet decoding failed because:\n" + e);
//$$                     e.printStackTrace();
//$$                     packet = new FFConfigPacket();
//$$                     packet.is_valid = false;
//$$                 }
//$$             } else {
//$$                 packet = new FFConfigPacket(buffer);
//$$                 packet.is_valid = false;
//$$             }
//$$             return packet;
//$$         }
    //#if MC > 12001
    //$$         public static void messageConsumer(FFConfigPacket packet, CustomPayloadEvent.Context ctx) {
    //$$         // Handle message
    //$$             if (packet.is_valid) {
    //$$                 FlowingFluids.config = packet;
    //$$                 FlowingFluids.info("- Server Config data received and synced");
    //$$                 traben.flowing_fluids.FlowingFluidsClient.onConfigSynced();
    //$$             } else {
    //$$                 FlowingFluids.error("- Server Config data received and failed to sync");
    //$$                 throw new RuntimeException("[Flowing Fluids] - Server Config data received and failed to sync");
    //$$             }
    //$$             ctx.setPacketHandled(true);
    //$$         }
    //#else
    //$$         public void messageConsumer(Supplier<NetworkEvent.Context> ctx) {
    //$$             // Handle message
    //$$             if (is_valid) {
    //$$                 // this runs on the network thread, so apply the config on the client thread, which reads it
    //$$                 // throughout each tick
    //$$                 ctx.get().enqueueWork(() -> {
    //$$                     FlowingFluids.config = this;
    //$$                     FlowingFluids.info("- Server Config data received and synced");
    //$$                     traben.flowing_fluids.FlowingFluidsClient.onConfigSynced();
    //$$                 });
    //$$             } else {
    //$$                 FlowingFluids.error("- Server Config data received and failed to sync");
    //$$                 throw new RuntimeException("[Flowing Fluids] - Server Config data received and failed to sync");
    //$$             }
    //$$             ctx.get().setPacketHandled(true);
    //$$         }
    //#endif
//$$
//$$
//$$         // A class MessagePacket
//$$         public void encoder(FriendlyByteBuf buffer) {
//$$             // Write to buffer
//$$             FlowingFluids.config.encodeToByteBuffer(buffer);
//$$         }
//$$     }
//$$
//$$ }
//#endif