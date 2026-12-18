package traben.flowing_fluids.config;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
//#if MC > 12100
import net.minecraft.util.ARGB;
//#else
//$$ import net.minecraft.resources.ResourceLocation;
//$$ import net.minecraft.util.FastColor;
//#endif
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import traben.flowing_fluids.FlowingFluids;
import traben.flowing_fluids.api.FlowingFluidsAPI;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The mod's settings, saved as flowing_fluids.json by Gson and synced from the server to every client, as both sides
 * must simulate fluids the same way.
 * <p>
 * Every public non transient field is saved. Fields are only ever added, renamed fields get a version suffix (e.g.
 * {@code waterLogFlowModeV2}) so old config files fall back to the new default. A new field must also be added to
 * {@link #encodeToByteBuffer} and {@link #setFromBuff} in the same position, and to {@link #validate} if it has a
 * limited range.
 */
public class FFConfig {
    public boolean flowToEdges = true;
    public boolean enableMod = true;
    public boolean enableDisplacement = true;
    public boolean enablePistonPushing = true;
    public float rainRefillChance = 0.3f;
    public float oceanRiverSwampRefillChance = 1f;
    public float evaporationChanceV2 = 1f;
    public float evaporationNetherChance = 1f;
    public boolean printRandomTicks = false;
    public boolean hideFlowingTexture = true;
    public LiquidHeight fullLiquidHeight = LiquidHeight.REGULAR;
    public float farmlandDrainWaterChance = 0.01f;
    public boolean debugWaterLevelColours = false;
    // V2: new default as leveled waterlogging lets waterloggable blocks hold partial water like regular fluid blocks
    public WaterLogFlowMode waterLogFlowModeV2 = WaterLogFlowMode.IN_AND_OUT;
    public int waterFlowDistance = 4;
    public int lavaFlowDistance = 2;
    public int lavaNetherFlowDistance = 4;
    public int waterTickDelay = 2;
    public int lavaTickDelay= 15;
    public int lavaNetherTickDelay = 5;
    public int randomTickLevelingDistance = 32;
    public float drinkWaterToBreedAnimalChance = 0.1f;
    public boolean encloseAllFluidOnWorldGen = true;
    public boolean announceWorldGenActions = false;
    public boolean easyPistonPump = true;
    public boolean waterFlowAffectsBoats = false;
    public boolean waterFlowAffectsEntities = true;
    public boolean waterFlowAffectsPlayers = false;
    public boolean waterFlowAffectsItems = true;
    public float infiniteWaterBiomeNonConsumeChance = 0.01f;
    public float infiniteWaterBiomeDrainSurfaceChance = 0.5f;
    public int minWaterLevelForIce = 4;
    public boolean rainFillsWaterHigherV2 = false;
    public int minLavaLevelForObsidian = 6;
    public boolean fastBiomeRefillAtSeaLevelOnly = false;
    public int playerBlockDistanceForFlowing = 0;
    public float concreteDrainsWaterChance = 0.5f;
    public float displacementDepthMultiplier = 1f;
    public DisplacementSounds displacementSounds = DisplacementSounds.BOTH;
    public float flowSoundChance = 0.15f;
    public int tickDelaySpread = 0; // not alterable via command, only for auto performance

    // Auto performance handling
    public AutoPerformance autoPerformanceMode = AutoPerformance.HIGH_QUALITY_DEFAULT;
    public int autoPerformanceUpdateRateSeconds = 10;
    public float autoPerformanceMSPTargetMultiplier = 0.9f;
    public boolean autoPerformanceShowMessages = true;


    // create mod options
    public CreateWaterWheelMode create_waterWheelMode = CreateWaterWheelMode.REQUIRE_FLOW_OR_RIVER;
    public boolean create_infinitePipes = false;
    public int create_waterWheelFlowMaxTickInterval = 80;

    // terrafirmacraft mod options, every interaction with it checks this, see FFTerraFirmaCraft#active
    public boolean tfc_enableCompat = true;

    // fluid blacklist
    public ObjectOpenHashSet<String> fluidBlacklist = new ObjectOpenHashSet<>();

    // sea level overrides
    public int defaultSeaLevelOverride = Integer.MIN_VALUE;
    public Int2IntOpenHashMap dimensionSeaLevelOverrides = new Int2IntOpenHashMap();

    public boolean hideStartMessage = false;

    // river flow, see FFRiverFlow. riverFlowEnabled is the master setting, it runs the server side calculations and
    // drives Create water wheels, the visuals and entity pushing can then be toggled on their own
    public boolean riverFlowEnabled = true;
    public boolean riverFlowVisuals = true;
    public boolean riverFlowPushesEntities = true;
    // fraction of horizontal speed item entities lose each tick in a river current, see MixinItemEntityRiverDrag
    public float riverFlowItemDrag = 0.15f;
    // animation speed of flowing fluid textures relative to vanilla, see MixinSpriteTicker
    public float flowingTextureSpeed = 0.5f;
    // fluid flow searches read block states straight from cached chunks, see FFChunkCachedReader
    public boolean chunkCachedSearchReads = true;

    /**
     * The server's leveled waterlogging launch settings, only set on a config received from a server, see
     * {@link FFLaunchConfig}. -1 when the server didn't send them, e.g. an older version of the mod.
     * Not saved to the config file.
     */
    public transient int serverLeveledWaterloggingMaxBlockStates = -1;
    public transient int serverBlocksWithWaterlogLevel = -1;
    /** The server's total block state count, -1 when the server didn't send it, e.g. an older version of the mod. */
    public transient int serverBlockStateCount = -1;

    /**
     * The version of the block state layout, and of the packets, a client and server must share. Raise it whenever the
     * block states change, or the packets change in a way an older version can't read. Mismatched clients are refused:
     * by Forge and NeoForge themselves, which compare their channel versions, and on Fabric by the client itself, see
     * {@link #readServerLayout}.
     * <ul>
     *     <li>1: 2.0.3, the first to send the layout</li>
     *     <li>2: leveled waterloggable blocks no longer have dry states below the full level, changing their state ids</li>
     * </ul>
     */
    public static final int PROTOCOL_VERSION = 2;

    /** The server's {@link #PROTOCOL_VERSION}, only set on a config received from a server, 0 for servers before 2.0.3. */
    public transient int serverProtocolVersion = 0;

    /**
     * Whether the mod applies its physics to this fluid: false for fluids in {@link FlowingFluidsAPI#IGNORED_FLUIDS_TAG}
     * or in {@link #fluidBlacklist}, true for {@code Fluids.EMPTY}. Called several times per fluid tick, so the common case
     * of an empty blacklist exits before building the fluid's id.
     */
    public boolean isFluidAllowed(Fluid fluid){
        if (fluid == null) return false;
        if (fluid == Fluids.EMPTY) return true;
        // fluids other mods have tagged to be ignored, see FlowingFluidsAPI.IGNORED_FLUIDS_TAG
        if (isTaggedIgnored(fluid)) return false;
        // quick most likely exit to avoid searching the blacklist
        if (fluidBlacklist.isEmpty()) return true;
        return !fluidBlacklist.contains(fluidId(fluid));
    }

    /** Whether the fluid is in {@link FlowingFluidsAPI#IGNORED_FLUIDS_TAG}, false before tags are loaded. */
    private static boolean isTaggedIgnored(Fluid fluid) {
        try {
            return fluid.defaultFluidState().is(FlowingFluidsAPI.IGNORED_FLUIDS_TAG);
        } catch (IllegalStateException e) {
            // tags are not bound yet, e.g. during Blocks bootstrap where block state caches query random ticking,
            // or on the client before joining a world. Treat as not tagged until tags load.
            return false;
        }
    }

    // fluid -> registry id string, avoids a registry lookup and string building on every blacklist check.
    // concurrent as this is also hit from world gen and client threads
    private static final Map<Fluid, String> FLUID_ID_CACHE = new ConcurrentHashMap<>();

    /** The fluid's registry id as a string, cached for registered fluids. */
    private static String fluidId(Fluid fluid) {
        String id = FLUID_ID_CACHE.get(fluid);
        if (id == null) {
            id = BuiltInRegistries.FLUID.getKey(fluid).toString();
            // only cache registered fluids, an unregistered fluid would resolve to the registry default key
            if (BuiltInRegistries.FLUID.getResourceKey(fluid).isPresent()) {
                FLUID_ID_CACHE.put(fluid, id);
            }
        }
        return id;
    }
    public boolean isFluidAllowed(FluidState fluid){
        return isFluidAllowed(fluid.getType());
    }

    public boolean isWaterAllowed(){
        return isFluidAllowed(Fluids.WATER);
    }

    /**
     * Whether fluid at this position should not flow because no player is within {@link #playerBlockDistanceForFlowing}
     * blocks, a performance setting, always false when that is 0. Fluid ticks skipped this way are delayed, not lost.
     */
    public boolean dontTickAtLocation(BlockPos pos, LevelAccessor level) {
        if (playerBlockDistanceForFlowing == 0) return false;

        int sqrDist = playerBlockDistanceForFlowing * playerBlockDistanceForFlowing;

        // if any player is within distance
        for(Player player2 : level.players()) {
            double i = player2.distanceToSqr(pos.getX(), pos.getY(), pos.getZ());
            if (i < sqrDist) return false;
        }
        return true;
    }

    public FFConfig() {
    }

    /**
     * Repairs values a hand-edited config file or a server config packet could hold but the commands never set: nulls
     * (Gson sets unknown enum names and explicit nulls to null), NaN, and numbers outside the ranges the commands allow.
     * Each repair is logged.
     *
     * @return this config, for chaining
     */
    public FFConfig validate() {
        final FFConfig def = new FFConfig();

        // nulls
        if (fullLiquidHeight == null) fullLiquidHeight = reset("fullLiquidHeight", def.fullLiquidHeight);
        if (waterLogFlowModeV2 == null) waterLogFlowModeV2 = reset("waterLogFlowModeV2", def.waterLogFlowModeV2);
        if (displacementSounds == null) displacementSounds = reset("displacementSounds", def.displacementSounds);
        if (autoPerformanceMode == null) autoPerformanceMode = reset("autoPerformanceMode", def.autoPerformanceMode);
        if (create_waterWheelMode == null) create_waterWheelMode = reset("create_waterWheelMode", def.create_waterWheelMode);
        if (fluidBlacklist == null) fluidBlacklist = reset("fluidBlacklist", def.fluidBlacklist);
        if (dimensionSeaLevelOverrides == null) dimensionSeaLevelOverrides = reset("dimensionSeaLevelOverrides", def.dimensionSeaLevelOverrides);

        // chances, 0-1
        rainRefillChance = clamp("rainRefillChance", rainRefillChance, 0, 1, def.rainRefillChance);
        oceanRiverSwampRefillChance = clamp("oceanRiverSwampRefillChance", oceanRiverSwampRefillChance, 0, 1, def.oceanRiverSwampRefillChance);
        evaporationChanceV2 = clamp("evaporationChanceV2", evaporationChanceV2, 0, 1, def.evaporationChanceV2);
        evaporationNetherChance = clamp("evaporationNetherChance", evaporationNetherChance, 0, 1, def.evaporationNetherChance);
        farmlandDrainWaterChance = clamp("farmlandDrainWaterChance", farmlandDrainWaterChance, 0, 1, def.farmlandDrainWaterChance);
        drinkWaterToBreedAnimalChance = clamp("drinkWaterToBreedAnimalChance", drinkWaterToBreedAnimalChance, 0, 1, def.drinkWaterToBreedAnimalChance);
        infiniteWaterBiomeNonConsumeChance = clamp("infiniteWaterBiomeNonConsumeChance", infiniteWaterBiomeNonConsumeChance, 0, 1, def.infiniteWaterBiomeNonConsumeChance);
        infiniteWaterBiomeDrainSurfaceChance = clamp("infiniteWaterBiomeDrainSurfaceChance", infiniteWaterBiomeDrainSurfaceChance, 0, 1, def.infiniteWaterBiomeDrainSurfaceChance);
        concreteDrainsWaterChance = clamp("concreteDrainsWaterChance", concreteDrainsWaterChance, 0, 1, def.concreteDrainsWaterChance);
        flowSoundChance = clamp("flowSoundChance", flowSoundChance, 0, 1, def.flowSoundChance);
        riverFlowItemDrag = clamp("riverFlowItemDrag", riverFlowItemDrag, 0, 1, def.riverFlowItemDrag);

        // other floats, same ranges as their commands
        flowingTextureSpeed = clamp("flowingTextureSpeed", flowingTextureSpeed, 0.05f, 1, def.flowingTextureSpeed);
        displacementDepthMultiplier = clamp("displacementDepthMultiplier", displacementDepthMultiplier, 0.1f, 3, def.displacementDepthMultiplier);
        if (!Float.isFinite(autoPerformanceMSPTargetMultiplier) || autoPerformanceMSPTargetMultiplier <= 0) {
            autoPerformanceMSPTargetMultiplier = reset("autoPerformanceMSPTargetMultiplier", def.autoPerformanceMSPTargetMultiplier);
        }

        // ints, same ranges as their commands
        waterFlowDistance = clamp("waterFlowDistance", waterFlowDistance, 0, 8);
        lavaFlowDistance = clamp("lavaFlowDistance", lavaFlowDistance, 0, 8);
        lavaNetherFlowDistance = clamp("lavaNetherFlowDistance", lavaNetherFlowDistance, 0, 8);
        waterTickDelay = clamp("waterTickDelay", waterTickDelay, 1, 255);
        lavaTickDelay = clamp("lavaTickDelay", lavaTickDelay, 1, 255);
        lavaNetherTickDelay = clamp("lavaNetherTickDelay", lavaNetherTickDelay, 1, 255);
        randomTickLevelingDistance = clamp("randomTickLevelingDistance", randomTickLevelingDistance, 0, 64);
        minWaterLevelForIce = clamp("minWaterLevelForIce", minWaterLevelForIce, 0, 8);
        minLavaLevelForObsidian = clamp("minLavaLevelForObsidian", minLavaLevelForObsidian, 0, 8);
        playerBlockDistanceForFlowing = clamp("playerBlockDistanceForFlowing", playerBlockDistanceForFlowing, 0, 256);
        autoPerformanceUpdateRateSeconds = clamp("autoPerformanceUpdateRateSeconds", autoPerformanceUpdateRateSeconds, 3, 3600);
        create_waterWheelFlowMaxTickInterval = clamp("create_waterWheelFlowMaxTickInterval", create_waterWheelFlowMaxTickInterval, 20, 9999);
        tickDelaySpread = clamp("tickDelaySpread", tickDelaySpread, 0, 255);

        return this;
    }

    /** Logs that a config value was reset and returns the default, for {@link #validate}. */
    private static <T> T reset(String name, T def) {
        FlowingFluids.warn("Config value [" + name + "] was missing or invalid, reset to default: " + def);
        return def;
    }

    /** Clamps a float config value into its range, logging any change, NaN and infinity reset to the default. */
    private static float clamp(String name, float value, float min, float max, float def) {
        if (!Float.isFinite(value)) return reset(name, def);
        if (value < min || value > max) {
            float clamped = Math.max(min, Math.min(max, value));
            FlowingFluids.warn("Config value [" + name + "] = " + value + " is outside " + min + " to " + max + ", using " + clamped);
            return clamped;
        }
        return value;
    }

    /** Clamps an int config value into its range, logging any change. */
    private static int clamp(String name, int value, int min, int max) {
        if (value < min || value > max) {
            int clamped = Math.max(min, Math.min(max, value));
            FlowingFluids.warn("Config value [" + name + "] = " + value + " is outside " + min + " to " + max + ", using " + clamped);
            return clamped;
        }
        return value;
    }

    //color range from red to blue over 8 steps
    public static int[] waterLevelColours ={

            //#if MC > 12100
            ARGB.color(255,0,0,255),
            ARGB.color(255,0,128,255),
            ARGB.color(255,0,255,192),
            ARGB.color(255,0,255,0),
            ARGB.color(255,255,255,0),
            ARGB.color(255,255,128,0),
            ARGB.color(255,255,0,0),
            ARGB.color(255,255,255,255)
            //#else
            //$$ FastColor.ARGB32.color(255,0,0,255),
            //$$ FastColor.ARGB32.color(255,0,128,255),
            //$$ FastColor.ARGB32.color(255,0,255,192),
            //$$ FastColor.ARGB32.color(255,0,255,0),
            //$$ FastColor.ARGB32.color(255,255,255,0),
            //$$ FastColor.ARGB32.color(255,255,128,0),
            //$$ FastColor.ARGB32.color(255,255,0,0),
            //$$ FastColor.ARGB32.color(255,255,255,255)
            //#endif
    };

    /** Decodes a config sent by the server, see {@link #setFromBuff}. */
    public FFConfig(FriendlyByteBuf buffer) {
        setFromBuff(buffer);
    }

    /**
     * Reads every setting from a server config packet, in exactly the order {@link #encodeToByteBuffer} wrote them, then
     * the server's block state layout, then validates the values as a modified server could send anything.
     */
    public void setFromBuff(FriendlyByteBuf buffer) {
        FlowingFluids.info("- Decoding server config packet from server.");
        //PRESERVE WRITE ORDER IN READ
        /////////////////////////////////////////
        flowToEdges = buffer.readBoolean();
        enableMod = buffer.readBoolean();
        enableDisplacement = buffer.readBoolean();
        enablePistonPushing = buffer.readBoolean();
        rainRefillChance = buffer.readFloat();
        oceanRiverSwampRefillChance = buffer.readFloat();
        evaporationChanceV2 = buffer.readFloat();
        evaporationNetherChance = buffer.readFloat();
        printRandomTicks = buffer.readBoolean();
        hideFlowingTexture = buffer.readBoolean();
        fullLiquidHeight = buffer.readEnum(LiquidHeight.class);
        farmlandDrainWaterChance = buffer.readFloat();
        debugWaterLevelColours = buffer.readBoolean();
        waterLogFlowModeV2 = buffer.readEnum(WaterLogFlowMode.class);
        waterFlowDistance = buffer.readVarInt();
        lavaFlowDistance = buffer.readVarInt();
        lavaNetherFlowDistance = buffer.readVarInt();
        waterTickDelay = buffer.readVarInt();
        lavaTickDelay = buffer.readVarInt();
        lavaNetherTickDelay = buffer.readVarInt();
        randomTickLevelingDistance = buffer.readVarInt();
        drinkWaterToBreedAnimalChance = buffer.readFloat();
        encloseAllFluidOnWorldGen = buffer.readBoolean();
        announceWorldGenActions = buffer.readBoolean();
        easyPistonPump = buffer.readBoolean();
        waterFlowAffectsBoats = buffer.readBoolean();
        waterFlowAffectsEntities = buffer.readBoolean();
        waterFlowAffectsPlayers = buffer.readBoolean();
        waterFlowAffectsItems = buffer.readBoolean();
        infiniteWaterBiomeNonConsumeChance = buffer.readFloat();
        infiniteWaterBiomeDrainSurfaceChance = buffer.readFloat();
        minWaterLevelForIce = buffer.readVarInt();
        rainFillsWaterHigherV2 = buffer.readBoolean();
        minLavaLevelForObsidian = buffer.readVarInt();
        fastBiomeRefillAtSeaLevelOnly = buffer.readBoolean();
        playerBlockDistanceForFlowing = buffer.readVarInt();
        concreteDrainsWaterChance = buffer.readFloat();
        displacementDepthMultiplier = buffer.readFloat();
        displacementSounds = buffer.readEnum(DisplacementSounds.class);
        flowSoundChance = buffer.readFloat();
        tickDelaySpread = buffer.readVarInt();

        // Auto performance handling
        autoPerformanceMode = buffer.readEnum(AutoPerformance.class);
        autoPerformanceUpdateRateSeconds = buffer.readVarInt();
        autoPerformanceMSPTargetMultiplier = buffer.readFloat();
        autoPerformanceShowMessages = buffer.readBoolean();


        // create mod options
        create_waterWheelMode = buffer.readEnum(CreateWaterWheelMode.class);
        create_infinitePipes = buffer.readBoolean();
        create_waterWheelFlowMaxTickInterval = buffer.readVarInt();

        // blacklist
        // Builtin read collection removed in 26.3
        int size = buffer.readVarInt();
        fluidBlacklist = new ObjectOpenHashSet<>(size);
        for (int i = 0; i < size; i++) {
            fluidBlacklist.add(buffer.readUtf());
        }

        defaultSeaLevelOverride = buffer.readVarInt();

        // readmap removed in 26.3
        dimensionSeaLevelOverrides = new Int2IntOpenHashMap();
        int mapSize = buffer.readVarInt();
        for (int i = 0; i < mapSize; i++) {
            int key = buffer.readInt();
            int value = buffer.readInt();
            dimensionSeaLevelOverrides.put(key, value);
        }

        hideStartMessage = buffer.readBoolean();
        riverFlowEnabled = buffer.readBoolean();
        riverFlowVisuals = buffer.readBoolean();
        riverFlowPushesEntities = buffer.readBoolean();
        riverFlowItemDrag = buffer.readFloat();
        flowingTextureSpeed = buffer.readFloat();
        chunkCachedSearchReads = buffer.readBoolean();

        readServerLayout(buffer);
        ///////////////////////////////////////////////

        // settings after the layout, only a server of this protocol version sends them
        if (serverProtocolVersion == PROTOCOL_VERSION && buffer.isReadable()) {
            tfc_enableCompat = buffer.readBoolean();
        }

        validate();
    }

    /**
     * Writes every setting into a config packet for a client, followed by the server's block state layout. The order must
     * match {@link #setFromBuff} exactly, and only new settings may be added, after the layout, so clients of every
     * version since 2.0.3 can still read the layout to refuse a mismatched server.
     */
    public void encodeToByteBuffer(FriendlyByteBuf buffer) {

        FlowingFluids.info("- Encoding server config packet for client.");

        //PRESERVE WRITE ORDER IN READ
        /////////////////////////////////////////
        buffer.writeBoolean(flowToEdges);
        buffer.writeBoolean(enableMod);
        buffer.writeBoolean(enableDisplacement);
        buffer.writeBoolean(enablePistonPushing);
        buffer.writeFloat(rainRefillChance);
        buffer.writeFloat(oceanRiverSwampRefillChance);
        buffer.writeFloat(evaporationChanceV2);
        buffer.writeFloat(evaporationNetherChance);
        buffer.writeBoolean(printRandomTicks);
        buffer.writeBoolean(hideFlowingTexture);
        buffer.writeEnum(fullLiquidHeight);
        buffer.writeFloat(farmlandDrainWaterChance);
        buffer.writeBoolean(debugWaterLevelColours);
        buffer.writeEnum(waterLogFlowModeV2);
        buffer.writeVarInt(waterFlowDistance);
        buffer.writeVarInt(lavaFlowDistance);
        buffer.writeVarInt(lavaNetherFlowDistance);
        buffer.writeVarInt(waterTickDelay);
        buffer.writeVarInt(lavaTickDelay);
        buffer.writeVarInt(lavaNetherTickDelay);
        buffer.writeVarInt(randomTickLevelingDistance);
        buffer.writeFloat(drinkWaterToBreedAnimalChance);
        buffer.writeBoolean(encloseAllFluidOnWorldGen);
        buffer.writeBoolean(announceWorldGenActions);
        buffer.writeBoolean(easyPistonPump);
        buffer.writeBoolean(waterFlowAffectsBoats);
        buffer.writeBoolean(waterFlowAffectsEntities);
        buffer.writeBoolean(waterFlowAffectsPlayers);
        buffer.writeBoolean(waterFlowAffectsItems);
        buffer.writeFloat(infiniteWaterBiomeNonConsumeChance);
        buffer.writeFloat(infiniteWaterBiomeDrainSurfaceChance);
        buffer.writeVarInt(minWaterLevelForIce);
        buffer.writeBoolean(rainFillsWaterHigherV2);
        buffer.writeVarInt(minLavaLevelForObsidian);
        buffer.writeBoolean(fastBiomeRefillAtSeaLevelOnly);
        buffer.writeVarInt(playerBlockDistanceForFlowing);
        buffer.writeFloat(concreteDrainsWaterChance);
        buffer.writeFloat(displacementDepthMultiplier);
        buffer.writeEnum(displacementSounds);
        buffer.writeFloat(flowSoundChance);
        buffer.writeVarInt(tickDelaySpread);

        // Auto performance handling
        buffer.writeEnum(autoPerformanceMode);
        buffer.writeVarInt(autoPerformanceUpdateRateSeconds);
        buffer.writeFloat(autoPerformanceMSPTargetMultiplier);
        buffer.writeBoolean(autoPerformanceShowMessages);

        // create mod options
        buffer.writeEnum(create_waterWheelMode);
        buffer.writeBoolean(create_infinitePipes);
        buffer.writeVarInt(create_waterWheelFlowMaxTickInterval);

        // blacklist
        // buffer.writeCollection(fluidBlacklist, FriendlyByteBuf::writeUtf);
        // Method removed in 26.3
        buffer.writeVarInt(fluidBlacklist.size());
        for (String fluid : fluidBlacklist) {
            buffer.writeUtf(fluid);
        }

        buffer.writeVarInt(defaultSeaLevelOverride);

        //buffer.writeMap(dimensionSeaLevelOverrides, FriendlyByteBuf::writeInt, FriendlyByteBuf::writeInt);
        // Method removed in 26.3
        buffer.writeVarInt(dimensionSeaLevelOverrides.size());
        for (Int2IntOpenHashMap.Entry entry : dimensionSeaLevelOverrides.int2IntEntrySet()) {
            buffer.writeInt(entry.getIntKey());
            buffer.writeInt(entry.getIntValue());
        }

        buffer.writeBoolean(hideStartMessage);
        buffer.writeBoolean(riverFlowEnabled);
        buffer.writeBoolean(riverFlowVisuals);
        buffer.writeBoolean(riverFlowPushesEntities);
        buffer.writeFloat(riverFlowItemDrag);
        buffer.writeFloat(flowingTextureSpeed);
        buffer.writeBoolean(chunkCachedSearchReads);

        // new settings go after the layout, which clients of every version since 2.0.3 must find here
        writeServerLayout(buffer);
        ///////////////////////////////////////////////

        buffer.writeBoolean(tfc_enableCompat);
    }

    /**
     * Writes the server's own block state layout, never a received config's: the protocol version, the launch settings,
     * and the counts that show whether a client built the same block states.
     * <p>
     * 2.0.3 wrote the launch setting's cap first and refuses servers whose cap is negative, as sent by none, so the
     * protocol version is written negated in its place. 2.0.3 clients then disconnect, rather than playing with different
     * block state ids, which Fabric doesn't check by itself.
     */
    public static void writeServerLayout(FriendlyByteBuf buffer) {
        buffer.writeVarInt(-PROTOCOL_VERSION);
        buffer.writeVarInt(FFLaunchConfig.leveledWaterloggingMaxBlockStates());
        buffer.writeVarInt(traben.flowing_fluids.FFWaterlogging.countBlocksWithLevelProperty());
        buffer.writeVarInt(net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY.size());
    }

    /** Reads the server's block state layout as written by {@link #writeServerLayout} or an older version. */
    public void readServerLayout(FriendlyByteBuf buffer) {
        // older than 2.0.3, it sends no layout
        if (!buffer.isReadable()) return;

        int first = buffer.readVarInt();
        if (first >= 0) {
            // 2.0.3, its cap comes first and it has no protocol version
            serverProtocolVersion = 1;
            serverLeveledWaterloggingMaxBlockStates = first;
            serverBlocksWithWaterlogLevel = buffer.readVarInt();
            return;
        }
        serverProtocolVersion = -first;
        // another version may lay out the rest differently
        if (serverProtocolVersion != PROTOCOL_VERSION) return;

        serverLeveledWaterloggingMaxBlockStates = buffer.readVarInt();
        serverBlocksWithWaterlogLevel = buffer.readVarInt();
        serverBlockStateCount = buffer.readVarInt();
    }

    /**
     * Leveled waterlogging changes the block state registry, a client and server with different versions or launch
     * settings have different block state ids, so blocks would show up wrong or crash the client.
     *
     * @return why the block states of the server this config was received from don't match this game's, or null if
     * they match
     */
    public String serverBlockStatesMismatch() {
        if (serverProtocolVersion != PROTOCOL_VERSION) {
            return "The server is running " + (serverProtocolVersion < PROTOCOL_VERSION ? "an older" : "a newer")
                    + " version of Flowing Fluids, whose block states don't match this client's.\n"
                    + "Use the same version of Flowing Fluids on the client and the server.";
        }
        int cap = FFLaunchConfig.leveledWaterloggingMaxBlockStates();
        if (serverLeveledWaterloggingMaxBlockStates != cap) {
            return "The server's [leveledWaterloggingMaxBlockStates] launch setting is " + serverLeveledWaterloggingMaxBlockStates
                    + " but this client's is " + cap + ".\n"
                    + "Set the same value in config/" + FFLaunchConfig.FILE_NAME + " and restart the game.";
        }
        int leveledBlocks = traben.flowing_fluids.FFWaterlogging.countBlocksWithLevelProperty();
        if (serverBlocksWithWaterlogLevel != leveledBlocks) {
            return "The server has " + serverBlocksWithWaterlogLevel + " blocks with leveled waterlogging but this client has " + leveledBlocks + ".\n"
                    + "The client and the server must have the same mods that add waterloggable blocks.";
        }
        int states = net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY.size();
        if (serverBlockStateCount != states) {
            // e.g. a mod that builds block states itself, so the impossible waterlog states were only skipped on one side
            return "The server has " + serverBlockStateCount + " block states but this client has " + states + ".\n"
                    + "The client and the server must have the same mods, in the same versions.";
        }
        return null;
    }

    /**
     * Which ways fluid may flow into and out of waterloggable blocks:
     * <ul>
     *     <li>{@code ONLY_IN}: fluid flows in, never out.</li>
     *     <li>{@code ONLY_OUT}: fluid flows out, never in.</li>
     *     <li>{@code IN_FROM_TOP_ELSE_OUT}: fluid flows in only from above, and out in any direction.</li>
     *     <li>{@code OUT_DOWN_ELSE_IN}: fluid flows out only downwards, and in from any direction.</li>
     *     <li>{@code IGNORE}: waterloggable blocks neither take nor give fluid.</li>
     *     <li>{@code IN_AND_OUT}: fluid flows freely, waterloggable blocks behave like fluid blocks.</li>
     * </ul>
     */
    public enum WaterLogFlowMode {
        ONLY_IN,
        ONLY_OUT,
        IN_FROM_TOP_ELSE_OUT,
        OUT_DOWN_ELSE_IN,
        IGNORE,
        IN_AND_OUT;

        /**
         * Legacy waterloggable blocks (modded blocks with their own waterlogged property) can only be full or empty,
         * so flowing both in and out of them would flicker endlessly, these use the old default instead.
         */
        public WaterLogFlowMode legacyFallback() {
            return this == IN_AND_OUT ? IN_FROM_TOP_ELSE_OUT : this;
        }

        /** Whether fluid may not flow down out of a waterloggable block. */
        public boolean blocksFlowOutDown(){
            return this == ONLY_IN || this == IGNORE;
        }

        /** Whether fluid may not flow into a waterloggable block, from above if {@code down}, else from the side. */
        public boolean blocksFlowIn(boolean down){
            if (down) return this == ONLY_OUT || this == IGNORE;
            return this == ONLY_OUT || this == IN_FROM_TOP_ELSE_OUT || this == IGNORE;
        }

        /** Whether fluid may not flow sideways out of a waterloggable block. */
        public boolean blocksFlowOutSides(){
            return this == ONLY_IN || this == OUT_DOWN_ELSE_IN || this == IGNORE;
        }
    }

    /**
     * When Create water wheels turn: always, with fluid flowing past them, in a river current, or with any or full fluid
     * around them. The {@code _OPPOSITE} modes spin the wheel the other way, and must stay after {@code RIVER_ONLY}, as
     * {@link #isCounterSpin} compares ordinals.
     */
    @SuppressWarnings("unused")
    public enum CreateWaterWheelMode {
        ALWAYS,
        REQUIRE_FLOW,
        REQUIRE_FLOW_OR_RIVER,
        REQUIRE_FLUID,
        REQUIRE_FULL_FLUID,
        RIVER_ONLY,
        REQUIRE_FLOW_OR_RIVER_OPPOSITE,
        REQUIRE_FLUID_OPPOSITE,
        REQUIRE_FULL_FLUID_OPPOSITE,
        ALWAYS_OPPOSITE,
        RIVER_ONLY_OPPOSITE;

        public boolean isCounterSpin() {
            return this.ordinal() > 5;
        }

        public boolean isRiver() {
            return this == REQUIRE_FLOW_OR_RIVER || this == REQUIRE_FLOW_OR_RIVER_OPPOSITE || this == RIVER_ONLY || this == RIVER_ONLY_OPPOSITE;
        }

        public boolean isRiverOnly() {
            return this == RIVER_ONLY || this == RIVER_ONLY_OPPOSITE;
        }

        public boolean needsFullFluid() {
            return this == REQUIRE_FULL_FLUID || this == REQUIRE_FULL_FLUID_OPPOSITE;
        }

        public boolean always(){
            return this == ALWAYS || this == ALWAYS_OPPOSITE;
        }

        public boolean needsFlow() {
            return this == REQUIRE_FLOW || this == REQUIRE_FLOW_OR_RIVER || this == REQUIRE_FLOW_OR_RIVER_OPPOSITE;
        }

    }

    /**
     * How high a fluid surface renders, and collides, for each amount, see MixinFlowingFluid#ff$differentRenderHeight:
     * <ul>
     *     <li>{@code REGULAR}: vanilla, amount / 9.</li>
     *     <li>{@code REGULAR_LOWER_BOUND}: like vanilla at 8, but 1 level renders almost flat.</li>
     *     <li>{@code BLOCK}: amount / 8, so a full block of fluid fills the whole block.</li>
     *     <li>{@code BLOCK_LOWER_BOUND}: fills the whole block at 8, and 1 level renders almost flat.</li>
     *     <li>{@code SLAB}: amount / 16, at most half a block.</li>
     *     <li>{@code CARPET}: always 1/16 of a block.</li>
     * </ul>
     */
    public enum LiquidHeight {
        REGULAR,
        REGULAR_LOWER_BOUND,
        BLOCK,
        BLOCK_LOWER_BOUND,
        SLAB,
        CARPET
    }

    /** Which fluid displacements play a bucket sound: those by pistons, by placed blocks, both or neither. */
    public enum DisplacementSounds {
        NONE,
        PISTON_ONLY,
        BLOCKS_ONLY,
        BOTH;

        /** Whether a displacement by a piston, or by a placed block when false, plays a sound. */
        public boolean allow(boolean isPiston) {
            return switch (this) {
                case NONE -> false;
                case BOTH -> true;
                case PISTON_ONLY -> isPiston;
                case BLOCKS_ONLY -> !isPiston;
            };
        }
    }

    /**
     * Automatic performance handling, which adjusts the performance settings to keep the server's tick time below its
     * target, see {@link traben.flowing_fluids.config.auto_perf.FFAutoPerformance}. The mode picks the quality, the fluid
     * behaviour settings it keeps, while the tick speed is lowered and raised with the server's load.
     */
    public enum AutoPerformance {
        OFF,
        HIGH_QUALITY_DEFAULT,
        MEDIUM_QUALITY,
        LOW_QUALITY;

        public boolean enabled() {
            return this != OFF;
        }

        /** The mode's name for chat messages, as " with {name}", or empty when off. */
        public String pretty() {
            if (this == OFF) return "";
            return " with " + pretty2();
        }

        /** The mode's display name, empty when off. */
        public String pretty2() {
            return switch (this) {
                case OFF -> "";
                case HIGH_QUALITY_DEFAULT -> "High Quality (Default)";
                case MEDIUM_QUALITY -> "Medium Quality";
                case LOW_QUALITY -> "Low Quality";
            };
        }
    }

    //#if MC <= 12001
    //$$ public static final ResourceLocation SERVER_CONFIG_PACKET_ID = traben.flowing_fluids.FFFluidUtils.res("flowing_fluids:server_config_packet");
    //#endif
}
