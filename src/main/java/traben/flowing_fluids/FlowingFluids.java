package traben.flowing_fluids;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import it.unimi.dsi.fastutil.Pair;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import traben.flowing_fluids.config.FFConfig;
import traben.flowing_fluids.networking.FFRiverFlowData;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

//#if FABRIC
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
//#elseif FORGE
//$$ import net.minecraftforge.fml.ModList;
//$$ import net.minecraftforge.fml.loading.FMLPaths;
//$$ import net.minecraftforge.fml.loading.LoadingModList;
//$$ import net.minecraftforge.forgespi.language.IModInfo;
//$$ import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
//$$ import net.minecraftforge.network.PacketDistributor;
//$$ import traben.flowing_fluids.networking.ForgePacketHandler;
//#else
//$$ import net.neoforged.fml.ModList;
//$$ import net.neoforged.fml.loading.FMLPaths;
//$$ import net.neoforged.fml.loading.LoadingModList;
//$$ import net.neoforged.neoforge.network.PacketDistributor;
//$$ import net.neoforged.neoforgespi.language.IModInfo;
//$$ import traben.flowing_fluids.networking.FFConfigDataNeoForge;
//#endif

/**
 * Common entry point and shared state of the mod, used by every loader.
 * <p>
 * Holds the active {@link FFConfig} (the server's own, or the one a client received from the server it joined), the
 * transient flags that let the mixins tell the mod's own fluid moves apart from other block changes, the registries of
 * blocks that don't displace fluid and biomes with infinite water, and the loader specific helpers for config files,
 * mod detection and networking.
 */
public class FlowingFluids {

    public static final String MOD_ID = "flowing_fluids";
    public final static Logger LOG = LoggerFactory.getLogger(MOD_ID);

    /**
     * True while the mod itself is moving fluid, e.g. during a fluid tick or a displacement, so the block changes it
     * makes are not treated as blocks displacing fluid, see {@link FFFluidUtils#displaceFluids}.
     */
    public static boolean isManeuveringFluids = false;
    /**
     * Set during a fluid tick that found a piston pushing up beneath the block below it (easy piston pumps) and
     * rescheduled itself, so the rest of that tick doesn't pull fluid down into the pump. Cleared when the tick ends.
     */
    public static boolean pistonTick = false;
    /** The direction blocks are moving in during a piston move, null when no piston is moving blocks. */
    public static @Nullable Direction lastPistonMoveDirection = null;
    /**
     * The block a piston is destroying on NeoForge, which removes it in BlockState#onDestroyedByPushReaction, in some
     * versions without the flags vanilla marks piston destruction with, see MixinPistonAirPlacementMarker.
     */
    public static @Nullable BlockPos pistonDestroyingPos = null;
    /** Debug: fluid ticks do nothing until this time in millis, set by the debug command that freezes fluids for 3 seconds. */
    public static long debug_killFluidUpdatesUntilTime = 0;
    /** Debug: world gen plugging places glowstone instead of a matching block, so plugs are easy to see. */
    public static boolean debug_plugWithGlowstone = false;
    /** Count of fluid blocks plugged during world gen since launch, shown by the debug commands. */
    public static final AtomicInteger waterPluggedThisSession = new AtomicInteger();

    /** True if the Create mod is loaded, enabling its compatibility, set in {@link #start()}. */
    public static boolean CREATE = false;
    /** True if the Twilight Forest mod is loaded, set in {@link #start()}. */
    public static boolean TWILIGHT_FOREST = false;
    /** True if TerraFirmaCraft is loaded, its compatibility also needs to be enabled, see {@link FFTerraFirmaCraft#active}, set in {@link #start()}. */
    public static boolean TERRAFIRMACRAFT = false;

    /**
     * Blocks that do not displace fluid when placed in it, by the source fluid they apply to, see
     * {@link FFFluidUtils#checkBlockIsNonDisplacer}. {@code Fluids.EMPTY} means all fluids. Filled with defaults in
     * {@link #start()} and by other mods through the API.
     */
    public static Map<Fluid, List<TagKey<Block>>> nonDisplacerTags = new Object2ObjectOpenHashMap<>();
    public static Map<Fluid, List<Block>> nonDisplacers = new Object2ObjectOpenHashMap<>();

    /**
     * As {@link #nonDisplacerTags} and {@link #nonDisplacers}, but by string id, for blocks and tags of mods that might
     * not be loaded, so nothing needs to resolve them at registration.
     */
    public static Map<Fluid, List<String>> nonDisplacerTagIds = new Object2ObjectOpenHashMap<>();
    public static Map<Fluid, List<String>> nonDisplacerIds = new Object2ObjectOpenHashMap<>();


    /** Biomes where water refills itself below sea level, see {@link FFFluidUtils#matchInfiniteBiomes}. */
    public static Set<TagKey<Biome>> infiniteBiomeTags = new HashSet<>();
    public static Set<ResourceKey<Biome>> infiniteBiomes = new HashSet<>();

    /**
     * The active config. On a dedicated or integrated server this is the local config file, on a client connected to a
     * server it is replaced by the config the server sent, so both sides simulate and render fluids the same way.
     */
    public static FFConfig config = new FFConfig();

    /**
     * Clears the flags that are only meant to be set during a single fluid tick, displacement or piston move.
     */
    public static void resetTransientFlags() {
        isManeuveringFluids = false;
        pistonTick = false;
        lastPistonMoveDirection = null;
        pistonDestroyingPos = null;
    }

    public static void info(String str) { LOG.info("[Flowing Fluids] {}", str); }
    public static void warn(String str) { LOG.warn("[Flowing Fluids] {}", str); }
    public static void error(String str) { LOG.error("[Flowing Fluids] {}", str); }

    /**
     * Common initialisation, called once by each loader's entry point: registers the default infinite water biomes and the
     * default non-displacing blocks (ice, sponges, obsidian for lava, the Twilight Forest portal), loads the config and
     * detects the mods that have compatibility code.
     */
    public static void start() {
        info("initialising.");

        infiniteBiomeTags.add(BiomeTags.IS_OCEAN);
        infiniteBiomeTags.add(BiomeTags.IS_RIVER);
        infiniteBiomeTags.add(BiomeTags.IS_BEACH);
        infiniteBiomes.add(Biomes.SWAMP);
        infiniteBiomes.add(Biomes.MANGROVE_SWAMP);

        var waterBlockList = new ArrayList<Block>();
        var lavaBlockList = new ArrayList<Block>();
        var waterBlockTagList = new ArrayList<TagKey<Block>>();
        var waterBlockListIds = new ArrayList<String>();

        waterBlockTagList.add(BlockTags.ICE);
        waterBlockList.add(Blocks.SPONGE);
        lavaBlockList.add(Blocks.OBSIDIAN);

        waterBlockListIds.add("twilightforest:twilight_portal");
        nonDisplacerTags.put(Fluids.WATER, waterBlockTagList);
        nonDisplacers.put(Fluids.WATER, waterBlockList);
        nonDisplacers.put(Fluids.LAVA, lavaBlockList);
        nonDisplacerIds.put(Fluids.WATER, waterBlockListIds);

        loadConfig();

        CREATE = isThisModLoaded("create");
        TWILIGHT_FOREST = isThisModLoaded("twilightforest");
        TERRAFIRMACRAFT = isThisModLoaded("tfc");
    }

    private static boolean showFirstMessage = true;

    /**
     * Sends the server's config to a player, called when they join and whenever a command or the API changes the config,
     * so their client predicts and renders fluids with the server's settings.
     * <p>
     * The first time this runs after launch it also tells the player the mod is loaded and whether automatic performance
     * handling is on, and, if Streams Reflowing is installed, how to avoid the two mods' river flows clashing.
     */
    public static void sendConfigToClient(ServerPlayer player) {
        if (showFirstMessage && !config.hideStartMessage) {
            var message = Component.literal("[Flowing Fluids mod loaded]\n")
                            .withStyle(ChatFormatting.GOLD)
                            .append(Component.literal("- Automatic performance handling is ")
                                    .withStyle(ChatFormatting.WHITE))
                            .append(Component.literal(config.autoPerformanceMode.enabled() ? "enabled" : "disabled")
                                    .withStyle(config.autoPerformanceMode.enabled() ? ChatFormatting.GREEN : ChatFormatting.RED))
                            .append(Component.literal(config.autoPerformanceMode.pretty() + ".\n- This will overwrite & handle performance settings automatically for you.\n- See ")
                                    .withStyle(ChatFormatting.WHITE))
                            .append(Component.literal("/flowing_fluids performance_and_presets")
                                    .withStyle(ChatFormatting.GRAY))
                            .append(Component.literal(" to change this or access other ready-made gameplay and performance settings presets.")
                                    .withStyle(ChatFormatting.WHITE));

            if (isThisModLoaded("streamsreflowing")) {
                boolean riverCurrents = FFRiverFlow.isEnabled();
                boolean textureHidden = config.hideFlowingTexture;
                if (riverCurrents || textureHidden) {
                    message.append(Component.literal("\n- Streams Reflowing is installed, which adds its own river flow, consider:")
                            .withStyle(ChatFormatting.WHITE));
                    if (riverCurrents) {
                        message.append(Component.literal("\n  - disabling Flowing Fluids river currents with ")
                                        .withStyle(ChatFormatting.WHITE))
                                .append(Component.literal("/flowing_fluids advanced_settings behaviour river_currents off")
                                        .withStyle(ChatFormatting.GRAY));
                    }
                    if (textureHidden) {
                        message.append(Component.literal("\n  - showing the flowing water texture so its rivers visibly flow with ")
                                        .withStyle(ChatFormatting.WHITE))
                                .append(Component.literal("/flowing_fluids advanced_settings appearance flowing_texture shown")
                                        .withStyle(ChatFormatting.GRAY));
                    }
                }
            }

            player.sendSystemMessage(message);
            showFirstMessage = false;
        }

        //#if FABRIC
        FriendlyByteBuf buf =
                //#if MC >= 26.1
                //$$ net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs.create();
                //#else
                net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
                //#endif

        // encoded and decoded here rather than sending the config itself: in singleplayer the payload can reach the
        // client without being serialized, this gives the client its own copy, with the server layout fields set
        FlowingFluids.config.encodeToByteBuffer(buf);
        ServerPlayNetworking.send(player,
                //#if MC > 12001
                traben.flowing_fluids.networking.FFConfigDataFabric.read(buf)
                //#else
                //$$ FFConfig.SERVER_CONFIG_PACKET_ID, buf
                //#endif
        );
        //#elseif FORGE
            //#if MC > 12001
            //$$ ForgePacketHandler.INSTANCE.send(new ForgePacketHandler.FFConfigPacket(), PacketDistributor.PLAYER.with(player));
            //#else
            //$$ ForgePacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(()-> player),new ForgePacketHandler.FFConfigPacket());
            //#endif
        //#else
        //$$ PacketDistributor.sendToPlayer(player, new FFConfigDataNeoForge());
        //#endif

        FlowingFluids.info("- Sending server config to [" + player.getName().getString() + "]");
    }

    /**
     * Sends a chunk's river flow data to a player, if it has any. Called just before the chunk itself is sent so
     * the client has the data when it first meshes the chunk.
     * <p>
     * Never computes on the main thread: if the data isn't ready it is computed in the background and sent late,
     * and the client re-meshes the chunk when it arrives.
     * <p>
     * Does nothing while river currents are disabled, so they use no networking.
     *
     * @param alreadySent the chunk was sent before this, e.g. when river currents are re-enabled, so the client must
     *                    re-mesh it even if the data is ready now
     */
    public static void sendRiverFlowToClient(ServerPlayer player, ServerLevel level, ChunkPos pos, boolean alreadySent) {
        if (!FFRiverFlow.isEnabled()) return;

        byte[] grid = FFRiverFlow.getGridIfReady(level, FFRiverFlow.chunkX(pos), FFRiverFlow.chunkZ(pos));
        if (grid != null) {
            if (RiverFlowTimer.enabled) RiverFlowTimer.sendsReady.increment();
            if (grid != FFRiverFlow.NO_RIVER) sendRiverFlowPacket(player, pos, grid, alreadySent);
            return;
        }

        if (RiverFlowTimer.enabled) RiverFlowTimer.sendsLate.increment();
        var server = level.getServer();
        FFRiverFlow.getGridAsync(level, FFRiverFlow.chunkX(pos), FFRiverFlow.chunkZ(pos))
                .whenComplete((computed, error) -> {
            if (error != null) {
                error("Failed to compute river flow data: " + error);
                return;
            }
            if (computed == FFRiverFlow.NO_RIVER) return;
            server.execute(() -> {
                // the player may have moved away or left while it was computing, or river currents were disabled
                if (FFRiverFlow.isEnabled()
                        && !player.hasDisconnected()
                        && player.level() == level
                        //#if MC > 1.20.1
                        && player.getChunkTrackingView().contains(pos)
                        //#else
                        //$$ && level.getChunkSource().chunkMap.getPlayers(pos, false).contains(player)
                        //#endif
                ) {
                    sendRiverFlowPacket(player, pos, computed, true);
                }
            });
        });
    }

    /**
     * The speed multiplier for the animated flowing fluid textures, from 0 to 1: 1 (vanilla speed) when the mod is
     * disabled or the setting is outside 0 to 1. Used by MixinSpriteTicker to slow down the flowing texture animation.
     */
    public static float flowingTextureSpeed() {
        if (!config.enableMod) return 1;
        float speed = config.flowingTextureSpeed;
        return speed >= 1 || speed <= 0 ? 1 : speed;
    }

    /**
     * Sends a chunk's river flow grid to a player over the loader's networking.
     *
     * @param late true if the chunk itself was already sent, so the client must re-mesh it to show the flow
     */
    private static void sendRiverFlowPacket(ServerPlayer player, ChunkPos pos, byte[] grid, boolean late) {
        var data = new FFRiverFlowData(FFRiverFlow.chunkKey(pos), grid, late);
        //#if FABRIC
            //#if MC > 12001
            ServerPlayNetworking.send(player, data);
            //#else
            //$$ FriendlyByteBuf buf = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
            //$$ data.write(buf);
            //$$ ServerPlayNetworking.send(player, FFFluidUtils.res(FFRiverFlowData.ID), buf);
            //#endif
        //#elseif FORGE
            //#if MC > 12001
            //$$ ForgePacketHandler.INSTANCE.send(data, PacketDistributor.PLAYER.with(player));
            //#else
            //$$ ForgePacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), data);
            //#endif
        //#else
        //$$ PacketDistributor.sendToPlayer(player, data);
        //#endif
    }

    /** The loader's config directory, where flowing_fluids.json and the launch config live. */
    public static Path getConfigDirectory() {
        //#if FABRIC
        return FabricLoader.getInstance().getConfigDir();
        //#else
        //$$ return FMLPaths.GAMEDIR.get().resolve(FMLPaths.CONFIGDIR.get());
        //#endif
    }

    /**
     * Whether a mod with this id is loaded. On Forge and NeoForge this falls back to the loading mod list, which exists
     * earlier during start up than the mod list, and returns false if neither is available.
     */
    public static boolean isThisModLoaded(String modId) {
        //#if FABRIC
        return FabricLoader.getInstance().isModLoaded(modId);
        //#elseif FORGE && MC >= 26.1
        //$$ try {
        //$$     List<IModInfo> list = ModList.getMods();
        //$$     if (list != null) {
        //$$         return list.stream().anyMatch(modInfo -> modInfo.getModId().equals(modId));
        //$$     } else {
        //$$         List<ModFileInfo> list2 = LoadingModList.getModFiles();
        //$$         if (list2 != null) {
        //$$             return list2.stream().anyMatch(modInfo ->
        //$$                     modInfo.getMods().stream().anyMatch(it ->
        //$$                             it.getModId().equals(modId)));
        //$$         } else {
        //$$             error("Forge ModList checking failed!");
        //$$         }
        //$$     }
        //$$ } catch (Exception e) {
        //$$     error("Forge ModList checking failed, via exception!");
        //$$ }
        //$$ return false;
        //#else
        //$$ try {
        //$$     ModList list = ModList.get();
        //$$     if (list != null) {
        //$$         return list.isLoaded(modId);
        //$$     } else {
        //$$         LoadingModList list2 = LoadingModList.get();
        //$$         if (list2 != null) {
        //$$             return list2.getModFileById(modId) != null;
        //$$         } else {
        //$$             error("Forge ModList checking failed!");
        //$$         }
        //$$     }
        //$$ } catch (Exception e) {
        //$$     error("Forge ModList checking failed, via exception!");
        //$$ }
        //$$ return false;
        //#endif
    }

    /** The ids of all loaded mods, or an empty list if the loader can't provide them yet. */
    public static List<String> modsLoaded() {
        //#if FABRIC
        return FabricLoader.getInstance().getAllMods().stream().map(modContainer -> modContainer.getMetadata().getId()).toList();
        //#elseif FORGE && MC >= 26.1
        //$$ try {
        //$$     List<IModInfo> list = ModList.getMods();
        //$$     if (list != null) {
        //$$         return list.stream().map(IModInfo::getModId).toList();
        //$$     } else {
        //$$         List<ModFileInfo> list2 = LoadingModList.getModFiles();
        //$$         if (list2 != null) {
        //$$             return list2.stream().flatMap(it -> it.getMods().stream()).map(IModInfo::getModId).toList();
        //$$         } else {
        //$$             error("Forge ModList checking failed!");
        //$$         }
        //$$     }
        //$$ } catch (Exception e) {
        //$$     error("Forge ModList checking failed, via exception!");
        //$$ }
        //$$ return List.of();
        //#else
        //$$ try {
        //$$     ModList list = ModList.get();
        //$$     if (list != null) {
        //$$         return list.getMods().stream().map(IModInfo::getModId).toList();
        //$$     } else {
        //$$         LoadingModList list2 = LoadingModList.get();
        //$$         if (list2 != null) {
        //$$             return list2.getModFiles().stream()
        //$$                     .flatMap(it -> it.getMods().stream())
        //$$                     .map(IModInfo::getModId)
        //$$                     .toList();
        //$$         } else {
        //$$             error("Forge ModList checking failed!");
        //$$         }
        //$$     }
        //$$ } catch (Exception e) {
        //$$     error("Forge ModList checking failed, via exception!");
        //$$ }
        //$$ return List.of();
        //$$
        //#endif
    }

    @SuppressWarnings("unused")
    public static boolean isForge() {
        return !isFabric();
    }

    public static boolean isFabric() {
        //#if FABRIC
        return true;
        //#else
        //$$ return false;
        //#endif
    }

    /**
     * Loads flowing_fluids.json from the config directory into {@link #config}, validating its values.
     * <p>
     * A missing file is created with the defaults. A file that can't be parsed is renamed to
     * {@code flowing_fluids.json.broken} so the user can recover their settings, and replaced with the defaults, so the
     * config is never left null. Afterwards river currents are started or stopped to match the loaded setting.
     */
    public static void loadConfig() {
        File configFile = new File(getConfigDirectory().toFile(), "flowing_fluids.json");
        Gson gson = new GsonBuilder().setPrettyPrinting().setLenient().create();

        if (configFile.exists()) {
            FFConfig loaded = null;
            try (Reader reader = Files.newBufferedReader(configFile.toPath(), StandardCharsets.UTF_8)) {
                loaded = gson.fromJson(reader, FFConfig.class);
                if (loaded == null) error("Config file is empty.");
            } catch (Exception e) {
                error("Config file could not be read: " + e);
            }

            if (loaded != null) {
                config = loaded.validate();
            } else {
                // keep the broken file for the user to fix or copy settings from, then continue with defaults,
                // the config must never be left null or stale, every setting is read through it
                File backup = new File(configFile.getParentFile(), "flowing_fluids.json.broken");
                try {
                    Files.move(configFile.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    error("Moved the unreadable config file to [" + backup.getName() + "], using default settings.");
                } catch (IOException e) {
                    error("Could not back up the unreadable config file, using default settings: " + e);
                }
                config = new FFConfig();
                saveConfig();
            }
        } else {
            config = new FFConfig();
            saveConfig();
        }
        FFRiverFlow.syncEnabledState();
    }

    /**
     * Writes {@link #config} to flowing_fluids.json in the config directory, creating the directory if needed. Errors are
     * logged, not thrown, since the game can continue with the config in memory.
     */
    public static void saveConfig() {
        // only trigger on client side when loading defaults
        File configFile = new File(getConfigDirectory().toFile(), "flowing_fluids.json");
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        if (!configFile.getParentFile().exists()) {
            //noinspection ResultOfMethodCallIgnored
            configFile.getParentFile().mkdirs();
        }
        try (Writer writer = Files.newBufferedWriter(configFile.toPath(), StandardCharsets.UTF_8)) {
            writer.write(gson.toJson(config));
        } catch (IOException e) {
            error("Config file could not be saved: " + e);
        }
    }
}
