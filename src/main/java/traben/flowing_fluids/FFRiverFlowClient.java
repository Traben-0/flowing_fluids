package traben.flowing_fluids;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Client side store of the river flow data sent by the server, see {@link FFRiverFlow}.
 * Read from chunk meshing threads, written on the main thread.
 */
public final class FFRiverFlowClient {

    /** Primitive keyed to avoid boxing on every lookup while meshing, so guarded by a read/write lock. */
    private static final Long2ObjectOpenHashMap<byte[]> DATA = new Long2ObjectOpenHashMap<>();
    private static final ReentrantReadWriteLock LOCK = new ReentrantReadWriteLock();
    /** Lets lookups skip the lock entirely when there is no data, e.g. away from rivers. */
    private static volatile boolean empty = true;

    private static Object dataLevel = null;
    private static boolean lastVisuals = true;

    private FFRiverFlowClient() {}

    /**
     * @param late sent after the chunk itself, so the chunk was already meshed without it
     */
    public static void receive(long chunkPos, byte[] grid, boolean late) {
        if (grid.length != FFRiverFlow.GRID_BYTES) return;
        var mc = Minecraft.getInstance();
        var level = mc.level;
        if (level == null) return;

        int chunkX = ChunkPos.getX(chunkPos);
        int chunkZ = ChunkPos.getZ(chunkPos);
        // a late packet can arrive after the chunk was dropped
        if (late && !level.hasChunk(chunkX, chunkZ)) return;

        LOCK.writeLock().lock();
        try {
            if (level != dataLevel) {
                DATA.clear();
                dataLevel = level;
            }
            DATA.put(chunkPos, grid);
            empty = false;
        } finally {
            LOCK.writeLock().unlock();
        }

        if (late && visualsEnabled()) {
            // only river water near sea level changes
            int seaLevel = FFFluidUtils.seaLevel(level);
            for (int sectionY = (seaLevel - FFRiverFlow.MAX_DEPTH_BELOW_SEA_LEVEL) >> 4; sectionY <= seaLevel >> 4; sectionY++) {
                level.setSectionDirtyWithNeighbors(chunkX, sectionY, chunkZ);
            }
        }
    }

    private static boolean visualsEnabled() {
        return FFRiverFlow.isEnabled() && FlowingFluids.config.riverFlowVisuals;
    }

    /**
     * Drops all river data if river currents were disabled, the server sends it all again when re-enabled, and
     * re-meshes chunks if the visuals changed. Tracked here rather than compared against the previous config, as in
     * single player the integrated server edits the shared config before the sync packet arrives.
     */
    public static void onConfigSynced() {
        if (!FFRiverFlow.isEnabled()) clear();

        boolean visuals = visualsEnabled();
        if (visuals != lastVisuals) {
            lastVisuals = visuals;
            var mc = Minecraft.getInstance();
            if (mc.level != null) {
                //#if MC >= 26.2
                //$$ mc.levelRenderer.invalidateCompiledGeometry(mc.level, mc.options, mc.gameRenderer.mainCamera(), mc.getBlockColors());
                //#else
                mc.levelRenderer.allChanged();
                //#endif
            }
        }
    }

    public static void drop(ChunkPos pos) {
        if (empty) return;
        LOCK.writeLock().lock();
        try {
            DATA.remove(FFRiverFlow.chunkKey(pos));
            empty = DATA.isEmpty();
        } finally {
            LOCK.writeLock().unlock();
        }
    }

    public static void clear() {
        LOCK.writeLock().lock();
        try {
            DATA.clear();
            empty = true;
            dataLevel = null;
        } finally {
            LOCK.writeLock().unlock();
        }
    }

    /**
     * Applies the mod's changes to the flow vector used for the fluid texture while meshing, shared by the vanilla
     * and sodium renderers.
     */
    public static Vec3 alterRenderFlow(Vec3 flow, BlockPos pos, FluidState state) {
        if (!FlowingFluids.config.enableMod) return flow;
        if (FlowingFluids.config.hideFlowingTexture) flow = Vec3.ZERO;

        // river current only shows on water that has no flow of its own
        if (flow.x == 0 && flow.z == 0 && !empty && visualsEnabled()) {
            // only a render region is available while meshing, so take the sea level from the client level
            var level = Minecraft.getInstance().level;
            if (level != null) {
                Vec3 river = flowAt(pos, state, FFFluidUtils.seaLevel(level));
                if (river != null) return river;
            }
        }
        return flow;
    }

    public static @Nullable Vec3 flowAt(BlockPos pos, FluidState state, int seaLevel) {
        byte[] grid = gridFor(pos, state, seaLevel);
        return grid == null ? null : FFRiverFlow.sampleGrid(grid, pos.getX() & 15, pos.getZ() & 15);
    }

    private static byte @Nullable [] gridFor(BlockPos pos, FluidState state, int seaLevel) {
        if (empty || !FFRiverFlow.canHaveRiverFlow(pos, state, seaLevel)) return null;
        LOCK.readLock().lock();
        try {
            return DATA.get(FFRiverFlow.chunkKey(pos.getX() >> 4, pos.getZ() >> 4));
        } finally {
            LOCK.readLock().unlock();
        }
    }
}
