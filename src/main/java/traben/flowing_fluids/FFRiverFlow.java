package traben.flowing_fluids;

import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.NoiseRouter;
//#if MC >= 26.3
//$$ import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
//#else
import net.minecraft.world.level.levelgen.DensityFunction;
//#endif
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A static, deterministic current for river water.
 * <p>
 * Direction is derived from the world gen noise router on the server:
 * <ul>
 *     <li>Rivers generate along the zero line of the {@code ridges} (weirdness) noise, so the river's path runs
 *     perpendicular to that noise's gradient.</li>
 *     <li>Which way along that path is downstream comes from tracing the river both ways and heading toward the
 *     half with lower {@code continents} (continentalness), i.e. toward the ocean.</li>
 * </ul>
 * <p>
 * Each 4x4 block cell (biome quart resolution) holds a direction and a 0-1 strength. Strength is 1 in river biomes and
 * fades out over a few cells around them, as river water is usually wider than the biome, and also fades out toward
 * river mouths and where the downstream direction is ambiguous. Both are interpolated per block, and a block has
 * a current where the interpolated strength is at least 0.5, which gives smooth rather than blocky edges.
 * <p>
 * Interpolating needs the neighbouring chunks' edge cells, so each chunk's data is a 6x6 grid: its own 4x4 cells plus
 * a 1 cell border. The server computes and caches it, and sends it to clients alongside chunks as the client cannot
 * compute it without the world seed.
 * <p>
 * Threading: computing only reads the noise router and biome source, never chunks, so it is safe on any thread.
 * Grids are computed on world gen threads as chunks generate, and otherwise on a background thread when first asked
 * for. The main thread only ever reads ready grids and never computes, see {@link #getGridIfReady}.
 */
public final class FFRiverFlow {

    /** Grid cells per side, the chunk's 4 cells plus a 1 cell border. */
    public static final int GRID = 6;
    /** Bytes per grid, an angle and a strength byte per cell. */
    public static final int GRID_BYTES = GRID * GRID * 2;

    /** Marker for chunks with no current at all. */
    public static final byte[] NO_RIVER = new byte[0];

    private static final int SERVER_CACHE_LIMIT = 16384;
    private static final double EPSILON = 1e-7;

    /** How far below sea level river water will have flow, rivers are rarely deeper than this. */
    public static final int MAX_DEPTH_BELOW_SEA_LEVEL = 12;

    /**
     * How many cells beyond the river biome the current extends, fading out. The visible edge, at half strength,
     * lands half way, see {@link #biomeStrength}.
     */
    private static final int RIVER_EDGE_EXTENSION = 3;

    /**
     * How many cells from a river biome cell the noise based minimum width can apply. Wider than
     * {@link #RIVER_EDGE_EXTENSION} so thin rivers, whose biome is patchy or missing for stretches, are bridged.
     */
    private static final int RIVER_SEARCH_RADIUS = 5;

    /**
     * Minimum half width of a river's current in blocks, measured from the river's centre line in the noise.
     * Vanilla's river biome band gets very thin where the noise is steep, this keeps thin rivers flowing.
     */
    private static final double RIVER_MIN_HALF_WIDTH = 8;
    /** Width of the fade either side of {@link #RIVER_MIN_HALF_WIDTH}, in blocks. */
    private static final double RIVER_WIDTH_FADE = 2;

    /**
     * The cheap noise test, see {@link #mayHaveRiverNearby}. River biomes need the ridges noise within about 0.05 of 0,
     * and no point of the searched area is more than ~10 blocks from a test sample, so if every sample is further
     * from 0 than this there can be no river biome in range. This allows the noise to change by ~0.035 per block.
     * The timer's "noise test misses" count checks this holds.
     */
    private static final double NOISE_TEST_THRESHOLD = 0.4;
    private static final int NOISE_TEST_SAMPLES = 5;

    private static final double[] COS = new double[256];
    private static final double[] SIN = new double[256];

    static {
        for (int i = 0; i < 256; i++) {
            double angle = i * (Math.PI * 2 / 256);
            COS[i] = Math.cos(angle);
            SIN[i] = Math.sin(angle);
        }
    }

    /**
     * Computes grids that weren't ready when their chunk was sent, 1 or 2 low priority daemon threads depending on the
     * cores available, so river currents never slow the main thread or keep the game from closing.
     */
    private static final ExecutorService BACKGROUND = Executors.newFixedThreadPool(
            Math.max(1, Math.min(2, Runtime.getRuntime().availableProcessors() / 4)),
            runnable -> {
                Thread thread = new Thread(runnable, "Flowing Fluids river current");
                thread.setDaemon(true);
                thread.setPriority(Thread.NORM_PRIORITY - 1);
                return thread;
            });

    /**
     * Everything needed to compute for a level, none of which touches chunks.
     * Per level LRU caches of: biome flags per chunk, computed 4x4 cells per chunk, and assembled 6x6 grids.
     */
    private static final class LevelData {
        /** biome at a quart position, from the biome source directly so it never touches chunks */
        final BiomeLookup biomes;
        /** world gen weirdness, rivers follow where it is near 0 */
        final NoiseField ridges;
        final NoiseField continents;
        final int seaY;

        /** Per chunk river biome flags, -1 when not computed yet. Each cache is LRU and synchronized on itself. */
        final Long2LongLinkedOpenHashMap biomeFlags = new Long2LongLinkedOpenHashMap();
        final Long2ObjectLinkedOpenHashMap<byte[]> cells = new Long2ObjectLinkedOpenHashMap<>();
        final Long2ObjectLinkedOpenHashMap<byte[]> grids = new Long2ObjectLinkedOpenHashMap<>();
        /** Grids being computed in the background, so a chunk requested again meanwhile shares the same future. */
        final Map<Long, CompletableFuture<byte[]>> pending = new ConcurrentHashMap<>();

        /**
         * Captures the level's biome source and the ridges and continents noises of its world gen, which can be sampled at
         * any position from any thread without generating chunks.
         */
        LevelData(ServerLevel level) {
            var chunkSource = level.getChunkSource();
            BiomeSource biomeSource = chunkSource.getGenerator().getBiomeSource();
            var randomState = chunkSource.randomState();
            //#if MC >= 26.3
            //$$ // density functions are compiled into samplers from 26.3, and the random state no longer exposes its router
            //$$ var resolver = biomeSource.createUncachedResolver(randomState);
            //$$ biomes = resolver::getNoiseBiome;
            //$$ if (chunkSource.getGenerator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator noiseGenerator) {
            //$$     NoiseRouter router = noiseGenerator.generatorSettings().value().noiseRouter();
            //$$     var ridgesSampler = randomState.getSampler(router.ridges());
            //$$     var continentsSampler = randomState.getSampler(router.continents());
            //$$     ridges = (x, y, z) -> ridgesSampler.sampleValue(SamplerContext.EMPTY_UNCACHED, x, y, z);
            //$$     continents = (x, y, z) -> continentsSampler.sampleValue(SamplerContext.EMPTY_UNCACHED, x, y, z);
            //$$ } else {
            //$$     // no noise terrain, so no rivers to follow
            //$$     ridges = (x, y, z) -> 1;
            //$$     continents = (x, y, z) -> 0;
            //$$ }
            //#else
            Climate.Sampler sampler = randomState.sampler();
            biomes = (qx, qy, qz) -> biomeSource.getNoiseBiome(qx, qy, qz, sampler);
            NoiseRouter router = randomState.router();
            DensityFunction ridgesFunction = router.ridges();
            DensityFunction continentsFunction = router.continents();
            ridges = (x, y, z) -> ridgesFunction.compute(new DensityFunction.SinglePointContext(x, y, z));
            continents = (x, y, z) -> continentsFunction.compute(new DensityFunction.SinglePointContext(x, y, z));
            //#endif
            seaY = FFFluidUtils.seaLevel(level) - 1;
            biomeFlags.defaultReturnValue(-1);
        }
    }

    /** Each level's data, weakly keyed so an unloaded level's caches can be collected. */
    private static final Map<ServerLevel, LevelData> LEVELS = Collections.synchronizedMap(new WeakHashMap<>());

    /** The level's data, created on first use. */
    private static LevelData data(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, LevelData::new);
    }

    private FFRiverFlow() {}

    //region enabling

    /** Whether river currents are active: the mod and its river currents setting are both on. */
    public static boolean isEnabled() {
        return FlowingFluids.config.enableMod && FlowingFluids.config.riverFlowEnabled;
    }

    /** Whether the server last saw river currents enabled, to act on the setting changing. */
    private static volatile boolean serverEnabled = true;

    /** Records the current state without acting on it, for when the config is first loaded. */
    public static void syncEnabledState() {
        serverEnabled = isEnabled();
    }

    /**
     * Called on the server after the config changes. Disabling drops all computed data and stops any further
     * computing and syncing. Re-enabling rechecks every chunk each player has loaded and sends any currents found.
     */
    public static void onServerConfigChanged(MinecraftServer server) {
        boolean enabled = isEnabled();
        if (enabled == serverEnabled) return;
        serverEnabled = enabled;

        if (!enabled) {
            LEVELS.clear();
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = (ServerLevel) player.level();
            //#if MC > 1.20.1
            player.getChunkTrackingView().forEach(pos -> FlowingFluids.sendRiverFlowToClient(player, level, pos, true));
            //#else
            //$$ int radius = server.getPlayerList().getViewDistance() + 1;
            //$$ var center = player.chunkPosition();
            //$$ var chunkMap = level.getChunkSource().chunkMap;
            //$$ for (int x = center.x - radius; x <= center.x + radius; x++) {
            //$$     for (int z = center.z - radius; z <= center.z + radius; z++) {
            //$$         var pos = new ChunkPos(x, z);
            //$$         if (chunkMap.getPlayers(pos, false).contains(player)) {
            //$$             FlowingFluids.sendRiverFlowToClient(player, level, pos, true);
            //$$         }
            //$$     }
            //$$ }
            //#endif
        }
    }

    //endregion

    //region reading

    /**
     * @return the river current at this position, or null if there is none or river currents are disabled.
     * Works on either side, the client going by the server's synced config.
     */
    public static @Nullable Vec3 flowAt(Level level, BlockPos pos, FluidState state) {
        if (!isEnabled()) return null;
        if (level instanceof ServerLevel serverLevel) return serverFlowAt(serverLevel, pos, state);
        if (level.isClientSide()) return FFRiverFlowClient.flowAt(pos, state, FFFluidUtils.seaLevel(level));
        return null;
    }

    /**
     * Never computes, if the chunk isn't ready it is queued for the background and there is no current until then.
     */
    public static @Nullable Vec3 serverFlowAt(ServerLevel level, BlockPos pos, FluidState state) {
        if (!canHaveRiverFlow(pos, state, FFFluidUtils.seaLevel(level))) return null;
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        byte[] grid = getGridIfReady(level, chunkX, chunkZ);
        if (grid == null) {
            if (RiverFlowTimer.enabled) RiverFlowTimer.lookupMisses.increment();
            getGridAsync(level, chunkX, chunkZ);
            return null;
        }
        return grid == NO_RIVER ? null : sampleGrid(grid, pos.getX() & 15, pos.getZ() & 15);
    }

    /**
     * Whether water at this position may have a river current: water within {@link #MAX_DEPTH_BELOW_SEA_LEVEL} blocks
     * below sea level. The chunk's grid decides whether it actually has one.
     */
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public static boolean canHaveRiverFlow(BlockPos pos, FluidState state, int seaLevel) {
        int y = pos.getY();
        return y < seaLevel && y >= seaLevel - MAX_DEPTH_BELOW_SEA_LEVEL
                && !state.isEmpty() && FFFluidUtils.isSame(state.getType(), Fluids.WATER);
    }

    /**
     * Interpolates a chunk's grid at a block, shared by both sides so they always agree.
     *
     * @return the current's direction, or null if the strength here is below half
     */
    public static @Nullable Vec3 sampleGrid(byte[] grid, int localX, int localZ) {
        // cell centres are at block 4c+2 for cells c = -1..4, stored at grid index c+1
        double fx = (localX + 0.5 - 2) / 4 + 1;
        double fz = (localZ + 0.5 - 2) / 4 + 1;
        int gx = (int) fx;
        int gz = (int) fz;
        double tx = fx - gx;
        double tz = fz - gz;

        double strength = 0, x = 0, z = 0;
        for (int ax = 0; ax < 2; ax++) {
            for (int az = 0; az < 2; az++) {
                int index = ((gx + ax) * GRID + gz + az) * 2;
                int cellStrength = grid[index + 1] & 0xFF;
                if (cellStrength == 0) continue;
                double weight = (ax == 0 ? 1 - tx : tx) * (az == 0 ? 1 - tz : tz) * (cellStrength / 255.0);
                int angle = grid[index] & 0xFF;
                strength += weight;
                x += weight * COS[angle];
                z += weight * SIN[angle];
            }
        }
        if (strength < 0.5) return null;
        double length = Math.sqrt(x * x + z * z);
        return length < 1e-6 ? null : new Vec3(x / length, 0, z / length);
    }

    //endregion

    //region scheduling

    /**
     * @return the chunk's grid, {@link #NO_RIVER} if it has no current, or null if not computed yet. Never computes.
     */
    public static byte @Nullable [] getGridIfReady(ServerLevel level, int chunkX, int chunkZ) {
        LevelData data = data(level);
        synchronized (data.grids) {
            return data.grids.getAndMoveToLast(chunkKey(chunkX, chunkZ));
        }
    }

    /**
     * @return the chunk's grid or {@link #NO_RIVER}, computed on the background thread if not ready, with concurrent
     * requests for the same chunk sharing one computation
     */
    public static CompletableFuture<byte[]> getGridAsync(ServerLevel level, int chunkX, int chunkZ) {
        byte[] ready = getGridIfReady(level, chunkX, chunkZ);
        if (ready != null) return CompletableFuture.completedFuture(ready);

        LevelData data = data(level);
        long key = chunkKey(chunkX, chunkZ);
        CompletableFuture<byte[]> existing = data.pending.get(key);
        if (existing != null) return existing;

        CompletableFuture<byte[]> created = new CompletableFuture<>();
        existing = data.pending.putIfAbsent(key, created);
        if (existing != null) return existing;

        BACKGROUND.execute(() -> {
            try {
                created.complete(computeGrid(data, chunkX, chunkZ, false));
            } catch (Throwable t) {
                created.completeExceptionally(t);
            } finally {
                data.pending.remove(key, created);
            }
        });
        return created;
    }

    /**
     * Computes the chunk's grid on the calling thread if it isn't ready, for use from world gen threads so most
     * chunks are ready by the time they are sent. Must not be called on the main thread.
     */
    public static void precompute(ServerLevel level, int chunkX, int chunkZ) {
        if (!isEnabled()) return;
        if (getGridIfReady(level, chunkX, chunkZ) == null) {
            computeGrid(data(level), chunkX, chunkZ, true);
        }
    }

    /** The size of every level's caches, for the river flow timer's results. */
    public static String cacheSizes() {
        StringBuilder builder = new StringBuilder();
        synchronized (LEVELS) {
            for (var entry : LEVELS.entrySet()) {
                LevelData data = entry.getValue();
                builder.append("\n - ").append(entry.getKey().dimension())
                        .append(": ").append(data.grids.size()).append(" grids, ")
                        .append(data.cells.size()).append(" cells, ")
                        .append(data.biomeFlags.size()).append(" biome flags, ")
                        .append(data.pending.size()).append(" pending");
            }
        }
        return builder.isEmpty() ? "none" : builder.toString();
    }

    //endregion

    //region computing

    /** Reads an LRU cache, marking the entry as recently used. */
    private static byte[] cached(Long2ObjectLinkedOpenHashMap<byte[]> cache, long key) {
        synchronized (cache) {
            return cache.getAndMoveToLast(key);
        }
    }

    /** Writes an LRU cache, dropping the least recently used entry once it holds {@link #SERVER_CACHE_LIMIT}. */
    private static void store(Long2ObjectLinkedOpenHashMap<byte[]> cache, long key, byte[] value) {
        synchronized (cache) {
            cache.putAndMoveToLast(key, value);
            if (cache.size() > SERVER_CACHE_LIMIT) cache.removeFirst();
        }
    }

    /**
     * The chunk's grid, from the cache or computed on the calling thread and cached.
     *
     * @param onWorldGen whether this runs on a world gen thread rather than in the background, only for the timer
     * @return the grid, or {@link #NO_RIVER}
     */
    private static byte[] computeGrid(LevelData data, int chunkX, int chunkZ, boolean onWorldGen) {
        long key = chunkKey(chunkX, chunkZ);
        // a race with another thread just means it gets computed twice to the same value
        byte[] grid = cached(data.grids, key);
        if (grid != null) return grid;

        long start = RiverFlowTimer.enabled ? System.nanoTime() : 0;
        grid = assembleGrid(data, chunkX, chunkZ);
        store(data.grids, key, grid);

        if (RiverFlowTimer.enabled) {
            RiverFlowTimer.gridNanos.add(System.nanoTime() - start);
            (onWorldGen ? RiverFlowTimer.gridsOnWorldGen : RiverFlowTimer.gridsInBackground).increment();
        }
        return grid;
    }

    /**
     * Builds a chunk's 6x6 grid from its own 4x4 cells and the neighbouring cell on each side, taken from the
     * neighbouring chunks' cells, so interpolation at the chunk's edges matches its neighbours exactly.
     *
     * @return the grid, or {@link #NO_RIVER} if every cell has no strength
     */
    private static byte[] assembleGrid(LevelData data, int chunkX, int chunkZ) {
        byte[] grid = new byte[GRID_BYTES];
        boolean any = false;
        for (int gx = 0; gx < GRID; gx++) {
            for (int gz = 0; gz < GRID; gz++) {
                // cell coordinate relative to this chunk, -1..4
                int cx = gx - 1;
                int cz = gz - 1;
                byte[] cells = getCells(data, chunkX + Math.floorDiv(cx, 4), chunkZ + Math.floorDiv(cz, 4));
                if (cells == NO_RIVER) continue;
                int from = (Math.floorMod(cx, 4) * 4 + Math.floorMod(cz, 4)) * 2;
                int to = (gx * GRID + gz) * 2;
                grid[to] = cells[from];
                grid[to + 1] = cells[from + 1];
                any |= cells[from + 1] != 0;
            }
        }
        return any ? grid : NO_RIVER;
    }

    /** The chunk's 4x4 cells, from the cache or computed and cached. */
    private static byte[] getCells(LevelData data, int chunkX, int chunkZ) {
        long key = chunkKey(chunkX, chunkZ);
        byte[] cells = cached(data.cells, key);
        if (cells == null) {
            long start = RiverFlowTimer.enabled ? System.nanoTime() : 0;
            cells = computeCells(data, chunkX, chunkZ);
            store(data.cells, key, cells);
            if (RiverFlowTimer.enabled) {
                RiverFlowTimer.cellNanos.add(System.nanoTime() - start);
                RiverFlowTimer.cellChunks.increment();
            }
        }
        return cells;
    }

    /**
     * @return the chunk's 4x4 cells as angle and strength byte pairs, or {@link #NO_RIVER}
     */
    private static byte[] computeCells(LevelData data, int chunkX, int chunkZ) {
        int seaY = data.seaY;
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;

        // cheap noise test first, most chunks are nowhere near a river
        if (!mayHaveRiverNearby(data.ridges, minX, minZ, seaY)) {
            if (RiverFlowTimer.enabled) {
                RiverFlowTimer.skippedByNoise.increment();
                // check the test isn't ruling out real rivers
                if (biomeStrength(data, chunkX, chunkZ) != null) RiverFlowTimer.noiseTestMisses.increment();
            }
            return NO_RIVER;
        }

        double[] biomeStrength = biomeStrength(data, chunkX, chunkZ);
        if (biomeStrength == null) {
            if (RiverFlowTimer.enabled) RiverFlowTimer.noRiverBiome.increment();
            return NO_RIVER;
        }

        ContinentField continents = sampleContinents(data.continents, minX, minZ, seaY);
        RidgeSamples ridges = sampleRidges(data.ridges, minX, minZ, seaY);

        // trace the river from the cell nearest its centre line to find which way is downstream
        int startI = -1, startJ = -1;
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                if (Double.isNaN(biomeStrength[i * 4 + j])) continue;
                double value = Math.abs(ridges.cellValue(i, j));
                if (value < nearest) {
                    nearest = value;
                    startI = i;
                    startJ = j;
                }
            }
        }
        long traceStart = RiverFlowTimer.enabled ? System.nanoTime() : 0;
        Downstream downstream = traceDownstream(data.ridges, data.continents,
                minX + startI * 4 + 2, minZ + startJ * 4 + 2, seaY);
        if (RiverFlowTimer.enabled) RiverFlowTimer.traceNanos.add(System.nanoTime() - traceStart);

        byte[] cells = new byte[32];
        boolean any = false;
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                int cell = i * 4 + j;
                if (Double.isNaN(biomeStrength[cell])) continue;
                any |= cellFlow(cells, cell * 2, biomeStrength[cell], ridges, continents, downstream, minX, minZ, i, j);
            }
        }
        if (RiverFlowTimer.enabled && any) RiverFlowTimer.withCurrent.increment();
        return any ? cells : NO_RIVER;
    }

    /**
     * Samples the ridges noise on a coarse grid over the chunk plus the biome search radius.
     *
     * @return false if no river biome can be in range, see {@link #NOISE_TEST_THRESHOLD}
     */
    private static boolean mayHaveRiverNearby(NoiseField ridgesFunc, int minX, int minZ, int y) {
        int margin = RIVER_SEARCH_RADIUS * 4;
        double spacing = (16 + margin * 2) / (double) (NOISE_TEST_SAMPLES - 1);
        for (int a = 0; a < NOISE_TEST_SAMPLES; a++) {
            for (int b = 0; b < NOISE_TEST_SAMPLES; b++) {
                int x = minX - margin + (int) Math.round(a * spacing);
                int z = minZ - margin + (int) Math.round(b * spacing);
                if (Math.abs(ridgesFunc.at(x, y, z)) < NOISE_TEST_THRESHOLD) return true;
            }
        }
        return false;
    }

    //endregion

    //region biomes

    /**
     * Each chunk's 16 river and ocean flags, from the biome source directly so no chunk is touched. Cached, as
     * neighbouring chunks' searches overlap heavily, and each lookup computes the climate from the noise.
     *
     * @return bits 0-15 river, 16-31 ocean, indexed by cell i * 4 + j
     */
    private static long biomeFlags(LevelData data, int chunkX, int chunkZ) {
        long key = chunkKey(chunkX, chunkZ);
        long flags;
        synchronized (data.biomeFlags) {
            flags = data.biomeFlags.getAndMoveToLast(key);
        }
        if (flags != -1) return flags;

        long start = RiverFlowTimer.enabled ? System.nanoTime() : 0;
        int quartY = data.seaY >> 2;
        flags = 0;
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                Holder<Biome> biome = data.biomes.at((chunkX << 2) + i, quartY, (chunkZ << 2) + j);
                int bit = i * 4 + j;
                if (biome.is(BiomeTags.IS_RIVER)) flags |= 1L << bit;
                if (biome.is(BiomeTags.IS_OCEAN)) flags |= 1L << (bit + 16);
            }
        }
        synchronized (data.biomeFlags) {
            data.biomeFlags.putAndMoveToLast(key, flags);
            if (data.biomeFlags.size() > SERVER_CACHE_LIMIT) data.biomeFlags.removeFirstLong();
        }
        if (RiverFlowTimer.enabled) {
            RiverFlowTimer.biomeNanos.add(System.nanoTime() - start);
            RiverFlowTimer.biomeChunks.increment();
        }
        return flags;
    }

    /**
     * Strength from distance to the nearest river biome cell, 1 in the river fading to 0 just past
     * {@link #RIVER_EDGE_EXTENSION} cells away.
     * <p>
     * Cells with no river biome within {@link #RIVER_SEARCH_RADIUS}, or in an ocean biome, are NaN and get no current
     * at all. Other cells may still get a current from the noise based minimum width in {@link #cellFlow}.
     *
     * @return per cell strengths, or null if all are NaN
     */
    private static double @Nullable [] biomeStrength(LevelData data, int chunkX, int chunkZ) {
        final int e = RIVER_SEARCH_RADIUS;
        final int size = 4 + e * 2;
        int originQX = (chunkX << 2) - e;
        int originQZ = (chunkZ << 2) - e;

        // the chunks the search covers
        int minChunkX = originQX >> 2;
        int minChunkZ = originQZ >> 2;
        int chunks = ((originQX + size - 1) >> 2) - minChunkX + 1;
        long[] flags = new long[chunks * chunks];
        for (int a = 0; a < chunks; a++) {
            for (int b = 0; b < chunks; b++) {
                flags[a * chunks + b] = biomeFlags(data, minChunkX + a, minChunkZ + b);
            }
        }

        boolean[] river = new boolean[size * size];
        boolean anyRiver = false;
        for (int a = 0; a < size; a++) {
            for (int b = 0; b < size; b++) {
                int qx = originQX + a;
                int qz = originQZ + b;
                long chunkFlags = flags[((qx >> 2) - minChunkX) * chunks + ((qz >> 2) - minChunkZ)];
                boolean isRiver = (chunkFlags & (1L << ((qx & 3) * 4 + (qz & 3)))) != 0;
                river[a * size + b] = isRiver;
                anyRiver |= isRiver;
            }
        }
        if (!anyRiver) return null;

        long ownFlags = flags[(chunkX - minChunkX) * chunks + (chunkZ - minChunkZ)];
        double[] strength = new double[16];
        Arrays.fill(strength, Double.NaN);
        boolean any = false;
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                int nearestSq = Integer.MAX_VALUE;
                for (int dx = -e; dx <= e; dx++) {
                    for (int dz = -e; dz <= e; dz++) {
                        int distSq = dx * dx + dz * dz;
                        if (distSq < nearestSq && river[(i + e + dx) * size + (j + e + dz)]) nearestSq = distSq;
                    }
                }
                if (nearestSq == Integer.MAX_VALUE) continue;
                if (nearestSq > 0 && (ownFlags & (1L << (i * 4 + j + 16))) != 0) continue; // ocean
                strength[i * 4 + j] = Math.max(0, 1 - Math.sqrt(nearestSq) / (RIVER_EDGE_EXTENSION + 1));
                any = true;
            }
        }
        return any ? strength : null;
    }

    //endregion

    //region tracing, which way is downstream

    /** Distance between steps while tracing a river. */
    private static final double TRACE_STEP = 8;
    /** Steps traced each way, the trace covers TRACE_STEP * TRACE_STEPS blocks either side. */
    private static final int TRACE_STEPS = 32;
    /** Half baseline of the ridges gradient while tracing, wider than a block to soften the finest octaves. */
    private static final int TRACE_GRADIENT_BASELINE = 6;
    /**
     * Difference in mean continentalness between the two traced halves below which downstream is ambiguous, i.e.
     * near a river's source or an inland low point, where the current fades out.
     */
    private static final double TRACE_MIN_DIFFERENCE = 0.01;
    private static final double TRACE_DIFFERENCE_FADE = 0.005;
    /** How closely a cell's river axis must line up with the traced direction to take its sign from it. */
    private static final double TRACE_MIN_ALIGNMENT = 0.3;

    /**
     * The downstream direction at the trace's start, and how confident it is as a 0-1 strength.
     */
    private record Downstream(double x, double z, double confidence) {}

    /**
     * Follows the river's centre line, the ridges zero line, a fixed distance both ways from a point and compares the
     * mean continentalness of each half. Downstream heads toward the lower, more oceanward, half.
     * <p>
     * Unlike comparing a cell's direction against the local direction of the ocean, this does not flip as a river
     * winds back and forth across that direction, and neighbouring chunks trace mostly the same stretch of river so
     * they agree.
     *
     * @return the downstream direction at the start, or null if the river could not be traced
     */
    private static @Nullable Downstream traceDownstream(NoiseField ridgesFunc, NoiseField continentsFunc,
                                                        double x, double z, int y) {
        // snap onto the centre line
        for (int k = 0; k < 3; k++) {
            double[] s = ridgeAt(ridgesFunc, x, z, y);
            double[] step = snapStep(s, TRACE_STEP);
            if (step == null) return null;
            x += step[0];
            z += step[1];
        }

        double[] s = ridgeAt(ridgesFunc, x, z, y);
        double gradientLength = Math.sqrt(s[1] * s[1] + s[2] * s[2]);
        if (gradientLength < EPSILON) return null;
        double tx = -s[2] / gradientLength;
        double tz = s[1] / gradientLength;

        double forward = traceMeanContinents(ridgesFunc, continentsFunc, x, z, y, tx, tz);
        double backward = traceMeanContinents(ridgesFunc, continentsFunc, x, z, y, -tx, -tz);
        if (Double.isNaN(forward) || Double.isNaN(backward)) return null;

        double confidence = fade(Math.abs(forward - backward), TRACE_MIN_DIFFERENCE, TRACE_DIFFERENCE_FADE);
        return forward < backward
                ? new Downstream(tx, tz, confidence)
                : new Downstream(-tx, -tz, confidence);
    }

    /**
     * @return the mean continentalness along the river traced from a point in a direction, or NaN if it got lost
     */
    private static double traceMeanContinents(NoiseField ridgesFunc, NoiseField continentsFunc,
                                              double x, double z, int y, double tx, double tz) {
        double sum = 0;
        int count = 0;
        for (int n = 0; n < TRACE_STEPS; n++) {
            x += tx * TRACE_STEP;
            z += tz * TRACE_STEP;

            double[] s = ridgeAt(ridgesFunc, x, z, y);
            // pull back onto the centre line, limited so it can't jump to a different river
            double[] step = snapStep(s, TRACE_STEP / 2);
            if (step == null) break;
            x += step[0];
            z += step[1];

            // continue along the centre line, keeping the same direction of travel
            double gradientLength = Math.sqrt(s[1] * s[1] + s[2] * s[2]);
            double nx = -s[2] / gradientLength;
            double nz = s[1] / gradientLength;
            if (nx * tx + nz * tz < 0) {
                nx = -nx;
                nz = -nz;
            }
            tx = nx;
            tz = nz;

            sum += continentsFunc.at((int) Math.round(x), y, (int) Math.round(z));
            count++;
        }
        return count == 0 ? Double.NaN : sum / count;
    }

    /** @return [value, gx, gz] of the ridges noise at a point */
    private static double[] ridgeAt(NoiseField ridgesFunc, double x, double z, int y) {
        int bx = (int) Math.round(x);
        int bz = (int) Math.round(z);
        int h = TRACE_GRADIENT_BASELINE;
        return new double[]{
                ridgesFunc.at(bx, y, bz),
                (ridgesFunc.at(bx + h, y, bz) - ridgesFunc.at(bx - h, y, bz)) / (2 * h),
                (ridgesFunc.at(bx, y, bz + h) - ridgesFunc.at(bx, y, bz - h)) / (2 * h)
        };
    }

    /**
     * A Newton step toward the ridges zero line, limited in length.
     *
     * @return the x,z offset, or null if the gradient is flat
     */
    private static double @Nullable [] snapStep(double[] s, double maxLength) {
        double gradientSq = s[1] * s[1] + s[2] * s[2];
        if (gradientSq < EPSILON * EPSILON) return null;
        double dx = -s[0] * s[1] / gradientSq;
        double dz = -s[0] * s[2] / gradientSq;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length > maxLength) {
            dx *= maxLength / length;
            dz *= maxLength / length;
        }
        return new double[]{dx, dz};
    }

    //endregion

    //region ridges, the river's path

    /** Spacing of the ridges sample grid. */
    private static final int RIDGE_STEP = 4;
    /** Smoothing radius around each cell, in grid squares. */
    private static final int RIDGE_RADIUS = 4;
    /** Grid squares per side: the chunk's 4 cells plus the smoothing radius either side. */
    private static final int RIDGE_SQUARES = 4 + RIDGE_RADIUS * 2;
    private static final int RIDGE_NODES = RIDGE_SQUARES + 1;
    private static final int RIDGE_MARGIN = RIDGE_RADIUS * RIDGE_STEP;
    /** Gaussian weights by square offset from the cell. */
    private static final double[] RIDGE_WEIGHTS = new double[RIDGE_RADIUS + 1];

    static {
        double sigma = RIDGE_MARGIN / 2.0;
        for (int k = 0; k <= RIDGE_RADIUS; k++) {
            double d = k * RIDGE_STEP;
            RIDGE_WEIGHTS[k] = Math.exp(-(d * d) / (2 * sigma * sigma));
        }
    }

    /**
     * The ridges noise has fine octaves that make its local gradient swing about, so gradients are sampled for every
     * grid square over the chunk plus a margin, then blurred per cell in {@link #cellFlow}.
     *
     * @param values the ridges value at each grid node
     * @param gradients interleaved x,z gradients per grid square
     */
    private record RidgeSamples(double[] values, double[] gradients) {
        /** @return the ridges value at the centre of a chunk cell, averaged from its grid square's corners */
        double cellValue(int i, int j) {
            int a = i + RIDGE_RADIUS;
            int b = j + RIDGE_RADIUS;
            return (values[a * RIDGE_NODES + b] + values[(a + 1) * RIDGE_NODES + b]
                    + values[a * RIDGE_NODES + b + 1] + values[(a + 1) * RIDGE_NODES + b + 1]) / 4;
        }
    }

    /**
     * Samples the ridges noise on a lattice around the chunk, and the gradient of each lattice square from its 4 corners,
     * so the river's centre line and direction can be traced without sampling the costly noise per block.
     */
    private static RidgeSamples sampleRidges(NoiseField ridgesFunc, int minX, int minZ, int y) {
        double[] values = new double[RIDGE_NODES * RIDGE_NODES];
        for (int a = 0; a < RIDGE_NODES; a++) {
            for (int b = 0; b < RIDGE_NODES; b++) {
                values[a * RIDGE_NODES + b] = ridgesFunc.at(
                        minX - RIDGE_MARGIN + a * RIDGE_STEP, y, minZ - RIDGE_MARGIN + b * RIDGE_STEP);
            }
        }

        double[] gradients = new double[RIDGE_SQUARES * RIDGE_SQUARES * 2];
        for (int a = 0; a < RIDGE_SQUARES; a++) {
            for (int b = 0; b < RIDGE_SQUARES; b++) {
                double v00 = values[a * RIDGE_NODES + b];
                double v10 = values[(a + 1) * RIDGE_NODES + b];
                double v01 = values[a * RIDGE_NODES + b + 1];
                double v11 = values[(a + 1) * RIDGE_NODES + b + 1];
                int index = (a * RIDGE_SQUARES + b) * 2;
                gradients[index] = (v10 + v11 - v00 - v01) / (2 * RIDGE_STEP);
                gradients[index + 1] = (v01 + v11 - v00 - v10) / (2 * RIDGE_STEP);
            }
        }
        return new RidgeSamples(values, gradients);
    }

    //endregion

    //region continents, toward the ocean

    /** Spacing of the world aligned continentalness lattice, a chunk always sits inside one lattice square. */
    private static final int CONTINENT_STEP = 32;
    /** Half baseline of each lattice node's gradient, wide to average out the noise's finer octaves. */
    private static final int CONTINENT_BASELINE = 32;

    /**
     * Continentalness below which rivers are considered to be meeting the ocean and have no current.
     * Vanilla's coast band is -0.19 to -0.11, with oceans below it.
     */
    private static final double RIVER_MOUTH_CONTINENTALNESS = -0.11;

    /**
     * How closely the river must line up with the ocean direction to pick a downstream sign. Where a river runs
     * nearly perpendicular to it, the sign is unreliable, so the water is left still rather than flipping.
     */
    private static final double MIN_OCEAN_ALIGNMENT = 0.2;

    /** Value and gradient at the 4 corners of the lattice square containing the chunk, as [value, gx, gz] each. */
    private record ContinentField(int originX, int originZ, double[] corners) {
        /** @return bilinear interpolated [value, gx, gz] at a block position */
        double[] at(double x, double z) {
            double fx = (x - originX) / CONTINENT_STEP;
            double fz = (z - originZ) / CONTINENT_STEP;
            double[] out = new double[3];
            for (int k = 0; k < 3; k++) {
                double c00 = corners[k], c10 = corners[3 + k], c01 = corners[6 + k], c11 = corners[9 + k];
                out[k] = c00 * (1 - fx) * (1 - fz) + c10 * fx * (1 - fz) + c01 * (1 - fx) * fz + c11 * fx * fz;
            }
            return out;
        }
    }

    /**
     * Samples on a world aligned lattice so neighbouring chunks interpolate between the same nodes, keeping the
     * ocean direction continuous across chunk borders.
     */
    private static ContinentField sampleContinents(NoiseField continentsFunc, int minX, int minZ, int y) {
        int originX = Math.floorDiv(minX, CONTINENT_STEP) * CONTINENT_STEP;
        int originZ = Math.floorDiv(minZ, CONTINENT_STEP) * CONTINENT_STEP;
        double[] corners = new double[12];
        for (int c = 0; c < 4; c++) {
            int x = originX + (c & 1) * CONTINENT_STEP;
            int z = originZ + (c >> 1) * CONTINENT_STEP;
            corners[c * 3] = continentsFunc.at(x, y, z);
            corners[c * 3 + 1] = (continentsFunc.at(x + CONTINENT_BASELINE, y, z) - continentsFunc.at(x - CONTINENT_BASELINE, y, z)) / (2 * CONTINENT_BASELINE);
            corners[c * 3 + 2] = (continentsFunc.at(x, y, z + CONTINENT_BASELINE) - continentsFunc.at(x, y, z - CONTINENT_BASELINE)) / (2 * CONTINENT_BASELINE);
        }
        return new ContinentField(originX, originZ, corners);
    }

    /** Biome at a quart position, wraps the version specific biome source API. */
    @FunctionalInterface
    private interface BiomeLookup {
        Holder<Biome> at(int quartX, int quartY, int quartZ);
    }

    /** A world gen noise sampled at a block position, wraps the version specific density function API. */
    @FunctionalInterface
    private interface NoiseField {
        double at(int x, int y, int z);
    }

    /** Same packing as vanilla's chunk position longs, whose helpers were renamed in 26.1. */
    public static long chunkKey(int chunkX, int chunkZ) {
        return (chunkX & 0xFFFFFFFFL) | (chunkZ & 0xFFFFFFFFL) << 32;
    }

    /** The packed key of a chunk position, see {@link #chunkKey(int, int)}. */
    public static long chunkKey(ChunkPos pos) {
        return chunkKey(chunkX(pos), chunkZ(pos));
    }

    /** A chunk position's x, a field before 26.1 and a record accessor after. */
    public static int chunkX(ChunkPos pos) {
        //#if MC >= 26.1
        //$$ return pos.x();
        //#else
        return pos.x;
        //#endif
    }

    /** A chunk position's z, a field before 26.1 and a record accessor after. */
    public static int chunkZ(ChunkPos pos) {
        //#if MC >= 26.1
        //$$ return pos.z();
        //#else
        return pos.z;
        //#endif
    }

    /** Width of the fade either side of {@link #RIVER_MOUTH_CONTINENTALNESS}. */
    private static final double RIVER_MOUTH_FADE = 0.03;
    /** Width of the fade either side of {@link #MIN_OCEAN_ALIGNMENT}. */
    private static final double OCEAN_ALIGNMENT_FADE = 0.1;

    /** @return a 0-1 fade that is 0.5 at the threshold */
    private static double fade(double value, double threshold, double halfWidth) {
        return Math.max(0, Math.min(1, 0.5 + (value - threshold) / (2 * halfWidth)));
    }

    //endregion

    //region combining

    /**
     * Writes the cell's angle and strength bytes.
     *
     * @return true if the cell has any strength
     */
    private static boolean cellFlow(byte[] out, int offset, double biomeStrength, RidgeSamples ridges,
                                    ContinentField continentField, @Nullable Downstream downstream,
                                    int minX, int minZ, int i, int j) {
        double[] continents = continentField.at(minX + i * 4 + 2, minZ + j * 4 + 2);

        // fade out where the river meets the ocean
        double mouthFade = fade(continents[0], RIVER_MOUTH_CONTINENTALNESS, RIVER_MOUTH_FADE);
        if (mouthFade <= 0) return false;
        double[] ridgeGradients = ridges.gradients();

        double oceanX = -continents[1];
        double oceanZ = -continents[2];
        double oceanLength = Math.sqrt(oceanX * oceanX + oceanZ * oceanZ);
        if (oceanLength < EPSILON) return false;
        oceanX /= oceanLength;
        oceanZ /= oceanLength;

        // blur the ridges gradient around the cell as an axis rather than a vector, by averaging the doubled angle,
        // so gradients either side of the river's zero line that point opposite ways reinforce rather than cancel.
        // the cell's own grid square is offset by the margin
        double sumCos = 0, sumSin = 0, sumMagnitude = 0, sumWeight = 0;
        for (int dx = -RIDGE_RADIUS; dx <= RIDGE_RADIUS; dx++) {
            for (int dz = -RIDGE_RADIUS; dz <= RIDGE_RADIUS; dz++) {
                int index = ((i + RIDGE_RADIUS + dx) * RIDGE_SQUARES + (j + RIDGE_RADIUS + dz)) * 2;
                double gx = ridgeGradients[index];
                double gz = ridgeGradients[index + 1];
                double weight = RIDGE_WEIGHTS[Math.abs(dx)] * RIDGE_WEIGHTS[Math.abs(dz)];
                // (gx + i*gz)^2, magnitude squared weighted double angle
                sumCos += weight * (gx * gx - gz * gz);
                sumSin += weight * (2 * gx * gz);
                sumMagnitude += weight * (gx * gx + gz * gz);
                sumWeight += weight;
            }
        }

        // minimum width from the noise: rivers follow the ridges zero line, so value / gradient approximates the
        // distance in blocks to the river's centre line, regardless of how thin vanilla made the biome here
        double gradientRms = Math.sqrt(sumMagnitude / sumWeight);
        double widthStrength = 0;
        if (gradientRms > EPSILON) {
            double distanceToCentre = Math.abs(ridges.cellValue(i, j)) / gradientRms;
            widthStrength = fade(-distanceToCentre, -RIVER_MIN_HALF_WIDTH, RIVER_WIDTH_FADE);
        }

        double strength = Math.min(Math.max(biomeStrength, widthStrength), mouthFade);
        if (strength <= 0) return false;

        double riverX, riverZ;
        double coherence = sumMagnitude < EPSILON * EPSILON ? 0 : Math.sqrt(sumCos * sumCos + sumSin * sumSin) / sumMagnitude;
        if (coherence > 0.1) {
            // halve the angle back to the ridges gradient axis, the river runs perpendicular to it
            double gradientAngle = Math.atan2(sumSin, sumCos) / 2;
            riverX = -Math.sin(gradientAngle);
            riverZ = Math.cos(gradientAngle);

            double alignment;
            double traced = downstream == null ? 0 : riverX * downstream.x() + riverZ * downstream.z();
            if (Math.abs(traced) >= TRACE_MIN_ALIGNMENT) {
                // point the same way as the traced river, fading out where downstream is ambiguous
                alignment = traced;
                strength = Math.min(strength, downstream.confidence());
            } else {
                // couldn't trace, or this cell belongs to a different river crossing the chunk at an angle, e.g. a
                // tributary. fall back to the local ocean direction, fading out where that is unreliable
                alignment = riverX * oceanX + riverZ * oceanZ;
                strength = Math.min(strength, fade(Math.abs(alignment), MIN_OCEAN_ALIGNMENT, OCEAN_ALIGNMENT_FADE));
            }
            if (alignment < 0) {
                riverX = -riverX;
                riverZ = -riverZ;
            }
        } else if (downstream != null) {
            // no clear river axis, follow the traced river
            riverX = downstream.x();
            riverZ = downstream.z();
            strength = Math.min(strength, downstream.confidence());
        } else {
            // no clear river axis, just head for the ocean
            riverX = oceanX;
            riverZ = oceanZ;
        }

        int strengthByte = (int) Math.round(strength * 255);
        if (strengthByte <= 0) return false;
        double angle = Math.atan2(riverZ, riverX);
        out[offset] = (byte) Math.floorMod((int) Math.round(angle / (Math.PI * 2) * 256), 256);
        out[offset + 1] = (byte) strengthByte;
        return true;
    }
    //endregion
}
