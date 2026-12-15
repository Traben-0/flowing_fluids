package traben.flowing_fluids;

import traben.flowing_fluids.config.FFCommands;

//#if FABRIC
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

/**
 * The loader's common entry point: registers the commands and, from 1.20.2 on Fabric, the packet types, then starts
 * the mod. On Forge and NeoForge the constructor does the same through their event buses.
 */
public class FlowingFluidsInit implements ModInitializer {
    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register(FFCommands::registerCommands);
        //#if MC > 1.20.1
        //#if MC >= 26.1
        //$$ net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(
        //#else
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C().register(
        //#endif
                traben.flowing_fluids.networking.FFConfigDataFabric.type,
                traben.flowing_fluids.networking.FFConfigDataFabric.CODEC);
        //#if MC >= 26.1
        //$$ net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(
        //#else
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C().register(
        //#endif
                traben.flowing_fluids.networking.FFRiverFlowData.TYPE,
                traben.flowing_fluids.networking.FFRiverFlowData.CODEC);
        //#endif
        FlowingFluids.start();
    }
}
//#elseif FORGE
//$$ import net.minecraft.client.gui.screens.Screen;
//$$ import net.minecraftforge.api.distmarker.Dist;
//$$ import net.minecraftforge.client.ConfigScreenHandler;
//$$ import net.minecraftforge.fml.IExtensionPoint;
//$$ import net.minecraftforge.fml.ModLoadingContext;
//$$ import net.minecraftforge.fml.common.Mod;
//$$ import net.minecraftforge.fml.loading.FMLEnvironment;
//$$ import java.util.function.Function;
//$$ import net.minecraftforge.common.MinecraftForge;
//$$ import net.minecraftforge.event.RegisterCommandsEvent;
//$$ import traben.flowing_fluids.networking.ForgePacketHandler;
    //#if MC >= 12106
    //$$ import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
    //#else
    //$$ import net.minecraftforge.eventbus.api.SubscribeEvent;
    //#endif
//$$
//$$ @net.minecraftforge.fml.common.Mod("flowing_fluids")
//$$ public class FlowingFluidsInit {
//$$     public FlowingFluidsInit() {
//$$         // Run our common setup.
//$$         ForgePacketHandler.init();
//$$         FlowingFluids.start();
        //#if MC >= 12106
        //$$ // Forge's event bus refuses to register a class with a single listener when it checks registrations strictly,
        //$$ // as it does in the dev environment
        //$$ RegisterCommandsEvent.BUS.addListener(FlowingFluidsInit::onRegisterCommandEvent);
        //#else
        //$$ MinecraftForge.EVENT_BUS.register(FlowingFluidsInit.class);
        //#endif
//$$     }
//$$
//$$     @SubscribeEvent
//$$     public static void onRegisterCommandEvent(RegisterCommandsEvent event) {
//$$         FlowingFluids.info("commands registered");
//$$         FFCommands.registerCommands(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
//$$     }
//$$ }
//#else
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.gui.screens.Screen;
//$$ import net.neoforged.fml.ModContainer;
//$$ import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
//$$ import net.neoforged.bus.api.SubscribeEvent;
//$$ import net.neoforged.fml.common.EventBusSubscriber;
//$$ import net.neoforged.neoforge.common.NeoForge;
//$$ import net.neoforged.neoforge.event.RegisterCommandsEvent;
//$$ import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
//$$ import net.neoforged.neoforge.network.registration.PayloadRegistrar;
//$$ import traben.flowing_fluids.networking.FFConfigData;
//$$ import traben.flowing_fluids.networking.FFConfigDataNeoForge;
//$$ import traben.flowing_fluids.networking.FFRiverFlowData;
//$$
//$$ import java.util.List;
//$$
//$$ @net.neoforged.fml.common.Mod("flowing_fluids")
//$$ public class FlowingFluidsInit {
//$$     public FlowingFluidsInit() {
//$$         NeoForge.EVENT_BUS.register(FlowingFluidsInit.class);
//$$         FlowingFluids.start();
//$$     }
//$$
//$$     @SubscribeEvent
//$$     public static void onRegisterCommandEvent(RegisterCommandsEvent event) {
//$$         FlowingFluids.info("commands registered");
//$$         FFCommands.registerCommands(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
//$$     }
//$$ }
//$$
    //#if MC >= 12106
    //$$ @EventBusSubscriber(modid = "flowing_fluids")
    //#else
    //$$ @EventBusSubscriber(modid = "flowing_fluids", bus = EventBusSubscriber.Bus.MOD)
    //#endif
//$$ class ModRegister {
//$$     @SubscribeEvent
//$$     public static void onPayloadRegister(RegisterPayloadHandlersEvent event) {
//$$         // the registrar's version, NeoForge refuses clients whose version differs, such as older versions of the mod
//$$         // with other block states, 2.0.3 and older registered "flowing_fluids" here
//$$         PayloadRegistrar registrar = event.registrar(String.valueOf(traben.flowing_fluids.config.FFConfig.PROTOCOL_VERSION));
//$$         registrar.playToClient(FFConfigData.type, FFConfigDataNeoForge.CODEC, (data, b) -> {
//$$             try {
//$$                 if (data.isValid()) {
//$$                     FlowingFluids.config = data.delegate;
//$$
//$$                     FlowingFluids.info("- Server Config data received and synced");
//$$                     b.enqueueWork(FlowingFluidsClient::onConfigSynced);
//$$                 } else {
//$$                     FlowingFluids.error("- Server Config data received and failed to sync, invalid data");
//$$                     throw new RuntimeException("[Flowing Fluids] - Server Config data received and failed to sync, invalid data");
//$$                 }
//$$             } catch (Exception e) {
//$$                 FlowingFluids.error("- Server Config data received and failed to sync, exception");
//$$                 throw new RuntimeException("[Flowing Fluids] - Server Config data received and failed to sync, exception", e);
//$$             }
//$$         });
//$$         registrar.playToClient(FFRiverFlowData.TYPE, FFRiverFlowData.CODEC, (data, context) ->
//$$                 context.enqueueWork(() -> FFRiverFlowClient.receive(data.chunkPos(), data.grid(), data.late())));
//$$     }
//$$ }
//#endif
