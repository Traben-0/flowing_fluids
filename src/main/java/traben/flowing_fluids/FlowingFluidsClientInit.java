package traben.flowing_fluids;

//#if FABRIC
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import traben.flowing_fluids.config.FFConfig;
import traben.flowing_fluids.networking.FFRiverFlowData;

/**
 * The loader's client entry point. On Fabric it registers the receivers for the server's config and river flow
 * packets, both applied on the client thread. Forge and NeoForge register their receivers elsewhere, see
 * ForgePacketHandler and FlowingFluidsInit.
 */
@net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
public class FlowingFluidsClientInit implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FlowingFluidsClient.start();

        //#if MC > 12001
                ClientPlayNetworking.registerGlobalReceiver(traben.flowing_fluids.networking.FFConfigData.type,
                (data, context) -> {
                    context.client().execute(() -> {
                                //create server config
                                if (!data.isValid()) {
                                    FlowingFluids.error("- Server Config data received and failed to sync, invalid data");
                                    throw new RuntimeException("[Flowing Fluids] - Invalid Server Config data received");
                                }
                                try {
                                    FlowingFluids.config = data.delegate;
                                    FlowingFluids.info("- Server Config data received and synced");
                                    FlowingFluidsClient.onConfigSynced();
                                } catch (Exception e) {
                                    FlowingFluids.error("- Server Config data received and failed to sync");
                                    throw new RuntimeException("[Flowing Fluids] - Server Config data received and failed to sync", e);
                                }
                            }
                    );
                });
        ClientPlayNetworking.registerGlobalReceiver(FFRiverFlowData.TYPE,
                (data, context) -> context.client().execute(() ->
                        FFRiverFlowClient.receive(data.chunkPos(), data.grid(), data.late())));
        //#else
        //$$ ClientPlayNetworking.registerGlobalReceiver(FFConfig.SERVER_CONFIG_PACKET_ID,
        //$$         (client, handler, buf, responseSender) -> {
        //$$
        //$$             try {
        //$$                 // decoded on the network thread, the buffer is released after this returns, but applied on the
        //$$                 // client thread, which reads the config throughout each tick
        //$$                 var config = new FFConfig(buf);
        //$$                 client.execute(() -> {
        //$$                     FlowingFluids.config = config;
        //$$                     FlowingFluids.info("- Server Config data received and synced");
        //$$                     FlowingFluidsClient.onConfigSynced();
        //$$                 });
        //$$             } catch (Exception e) {
        //$$                 FlowingFluids.error("- Server Config data received and failed to sync");
        //$$                 throw new RuntimeException("[Flowing Fluids] - Server Config data received and failed to sync", e);
        //$$             }
        //$$
        //$$         });
        //$$ ClientPlayNetworking.registerGlobalReceiver(FFFluidUtils.res(FFRiverFlowData.ID),
        //$$         (client, handler, buf, responseSender) -> {
        //$$             // read on the network thread, the buffer is released after this returns
        //$$             var data = FFRiverFlowData.read(buf);
        //$$             client.execute(() -> FFRiverFlowClient.receive(data.chunkPos(), data.grid(), data.late()));
        //$$         });
        //#endif
    }



//#elseif FORGE
//$$ // not a @Mod: Forge constructs only the first @Mod class it finds for a mod id, which could then be this empty one
//$$ // rather than FlowingFluidsInit, leaving the mod uninitialised
//$$ public class FlowingFluidsClientInit {
//#else
//$$ @net.neoforged.fml.common.Mod("flowing_fluids")
//$$ public class FlowingFluidsClientInit {
//#endif
}
