package traben.flowing_fluids;

import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

/**
 * Surrounds generated fluid sources with solid blocks wherever they could otherwise flow away.
 * <p>
 * World gen runs this at the end of each chunk's feature step (see MixinAfterChunkGen), in two parts:
 * <ol>
 *     <li>{@link #processChunk}: every fluid source in the centre chunk, plus the neighbouring source columns that
 *     touch it, since the centre chunk's features may have carved air beside them.</li>
 *     <li>{@link #processRecordedWrites}: the blocks the centre chunk's features wrote into neighbouring chunks
 *     (recorded by MixinWorldGenRegion). Those chunks may already have been plugged, so anything written into them
 *     afterwards is checked here.</li>
 * </ol>
 * Together these cover every block change made by the feature step, regardless of the order chunks generate in.
 */
public class PlugWaterFeature {

    /** Directions a fluid source can flow out to. */
    private static final Direction[] FLOW_DIRS = {
            Direction.NORTH,
            Direction.SOUTH,
            Direction.EAST,
            Direction.WEST,
            Direction.DOWN
    };

    /** Directions, from a position, of the neighbours whose fluid could flow into that position. */
    private static final Direction[] INFLOW_DIRS = {
            Direction.NORTH,
            Direction.SOUTH,
            Direction.EAST,
            Direction.WEST,
            Direction.UP
    };

    /**
     * Read and write access to the 3x3 chunks around a centre chunk. During world gen this matches the feature
     * step's write radius; chunks further out may not have their terrain yet, so they are never touched.
     */
    private static final class Area {
        final LevelAccessor level;
        final int centreX;
        final int centreZ;
        final int seaLevel;
        private final ChunkAccess[] chunks = new ChunkAccess[9];
        private final boolean[] looked = new boolean[9];
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final BlockPos[] targets = new BlockPos[FLOW_DIRS.length];

        Area(LevelAccessor level, ChunkPos centrePos, ChunkAccess centre) {
            this.level = level;
            this.centreX = SectionPos.blockToSectionCoord(centrePos.getMinBlockX());
            this.centreZ = SectionPos.blockToSectionCoord(centrePos.getMinBlockZ());
            this.seaLevel = FFFluidUtils.seaLevel(level) - 5;
            chunks[4] = centre;
            looked[4] = true;
        }

        /** @return the chunk holding this block position, or null when it is outside the area or not loaded. */
        @Nullable ChunkAccess chunkAt(int blockX, int blockZ) {
            int dx = SectionPos.blockToSectionCoord(blockX) - centreX;
            int dz = SectionPos.blockToSectionCoord(blockZ) - centreZ;
            if (dx < -1 || dx > 1 || dz < -1 || dz > 1) return null;
            int i = (dx + 1) * 3 + (dz + 1);
            if (!looked[i]) {
                looked[i] = true;
                chunks[i] = level.hasChunk(centreX + dx, centreZ + dz) ? level.getChunk(centreX + dx, centreZ + dz) : null;
            }
            return chunks[i];
        }

        @Nullable ChunkAccess chunkAt(BlockPos pos) {
            return chunkAt(pos.getX(), pos.getZ());
        }
    }

    /** Plugs every fluid source in this chunk, and the neighbouring sources that touch it, that could flow away. */
    public static void processChunk(LevelAccessor level, ChunkPos chunk, ChunkAccess chunkAccess) {
        Area area = new Area(level, chunk, chunkAccess);
        int minX = chunk.getMinBlockX();
        int minZ = chunk.getMinBlockZ();

        scanSources(area, chunkAccess, 0, 16, 0, 16);

        // sources in the neighbouring columns that touch this chunk
        ChunkAccess west = area.chunkAt(minX - 1, minZ);
        if (west != null) scanSources(area, west, 15, 16, 0, 16);
        ChunkAccess east = area.chunkAt(minX + 16, minZ);
        if (east != null) scanSources(area, east, 0, 1, 0, 16);
        ChunkAccess north = area.chunkAt(minX, minZ - 1);
        if (north != null) scanSources(area, north, 0, 16, 15, 16);
        ChunkAccess south = area.chunkAt(minX, minZ + 16);
        if (south != null) scanSources(area, south, 0, 16, 0, 1);
    }

    /**
     * Checks blocks that world gen wrote outside the centre chunk: plugs any fluid source written there, and any
     * source next to a written block that fluid could now flow into.
     */
    public static void processRecordedWrites(LevelAccessor level, ChunkAccess centre, LongList writes) {
        Area area = new Area(level, centre.getPos(), centre);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();

        for (int i = 0, size = writes.size(); i < size; i++) {
            pos.set(writes.getLong(i));
            ChunkAccess chunk = area.chunkAt(pos);
            if (chunk == null || chunk.isOutsideBuildHeight(pos)) continue;

            BlockState state = chunk.getBlockState(pos);
            if (isFluidSource(state)) {
                plugAround(area, pos, state);
            }
            for (Direction dir : INFLOW_DIRS) {
                neighbour.setWithOffset(pos, dir);
                ChunkAccess neighbourChunk = area.chunkAt(neighbour);
                if (neighbourChunk == null || neighbourChunk.isOutsideBuildHeight(neighbour)) continue;
                BlockState neighbourState = neighbourChunk.getBlockState(neighbour);
                if (isFluidSource(neighbourState)) {
                    plugAround(area, neighbour, neighbourState);
                }
            }
        }
    }

    /** @return true if writing this state during world gen could give a fluid somewhere new to flow, or a new fluid. */
    public static boolean couldOpenLeak(BlockState state) {
        return !state.getFluidState().isEmpty() || !blocksFluid(state);
    }

    /** @return true if fluid can never flow into this block, ignoring waterloggable blocks. Cheap, for early outs. */
    private static boolean blocksFluid(BlockState state) {
        //#if MC >= 26.3
        //$$ return !state.isAir() && !state.is(BlockTags.WASHED_AWAY_BY_FLUIDS);
        //#else
        return state.blocksMotion();
        //#endif
    }

    /** Plugs the fluid sources in the given local x and z range of a chunk, over its full height. */
    private static void scanSources(Area area, ChunkAccess chunk, int x1, int x2, int z1, int z2) {
        int minSectionY;
        int maxSectionY; // exclusive
        //#if MC > 1.21
        minSectionY = chunk.getMinSectionY();
        maxSectionY = chunk.getMaxSectionY() + 1; // getMaxSectionY() is inclusive
        //#else
        //$$ minSectionY = chunk.getMinSection();
        //$$ maxSectionY = chunk.getMaxSection(); // already exclusive
        //#endif

        final ChunkPos chunkPos = chunk.getPos();
        final int originX = chunkPos.getMinBlockX();
        final int originZ = chunkPos.getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int sectionY = minSectionY; sectionY < maxSectionY; ++sectionY) {
            LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sectionY));
            // air only sections can't hold fluid, and the palette check skips sections without any allowed source
            if (section.hasOnlyAir() || !section.maybeHas(PlugWaterFeature::isFluidSource)) continue;

            final int originY = SectionPos.sectionToBlockCoord(sectionY);
            for (int y = 0; y < 16; ++y) {
                for (int z = z1; z < z2; ++z) {
                    for (int x = x1; x < x2; ++x) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (isFluidSource(state)) {
                            plugAround(area, pos.set(originX + x, originY + y, originZ + z), state);
                        }
                    }
                }
            }
        }
    }

    /**
     * Fills every spot this source could flow into, as long as it touches another source. Lone sources are left
     * alone. A neighbour outside the area can't be read, so it is assumed to be a source.
     */
    private static void plugAround(Area area, BlockPos source, BlockState sourceState) {
        FluidState fluid = sourceState.getFluidState();
        BlockPos.MutableBlockPos cursor = area.cursor;
        BlockPos[] targets = area.targets;
        int targetCount = 0;
        boolean touchesSource = false;

        for (Direction dir : FLOW_DIRS) {
            cursor.setWithOffset(source, dir);
            ChunkAccess chunk = area.chunkAt(cursor);
            if (chunk == null) {
                touchesSource = true;
                continue;
            }
            if (chunk.isOutsideBuildHeight(cursor)) continue;

            BlockState state = chunk.getBlockState(cursor);
            if (isFluidSource(state)) {
                touchesSource = true;
            } else if (canLeakInto(area.level, source, sourceState, fluid, dir, cursor, state)) {
                targets[targetCount++] = cursor.immutable();
            }
        }

        if (!touchesSource) return;
        for (int i = 0; i < targetCount; i++) {
            BlockPos target = targets[i];
            ChunkAccess chunk = area.chunkAt(target);
            if (chunk != null) fillBlock(chunk, target, area.seaLevel);
        }
    }

    /**
     * Uses the same rule as fluid flow, so plants, snow layers and other blocks the fluid would wash through get
     * plugged too, not only air. Blocks that already hold a fluid, can be waterlogged, or have a block entity are
     * kept, so structures are not damaged.
     */
    private static boolean canLeakInto(LevelAccessor level, BlockPos source, BlockState sourceState, FluidState fluid,
                                       Direction dir, BlockPos target, BlockState targetState) {
        if (!targetState.getFluidState().isEmpty()) return false;
        boolean air = targetState.isAir();
        if (air) {
            // a plain fluid block has no shape to block the way, so skip the slower flow check
            if (sourceState.getBlock() instanceof LiquidBlock) return true;
        } else if (blocksFluid(targetState) // solid blocks never hold fluid, cheap check for the common case
                || targetState.hasBlockEntity()
                || targetState.getBlock() instanceof LiquidBlockContainer) {
            return false;
        }
        if (fluid.getType() instanceof FlowingFluid flowing) {
            return FFFluidUtils.canFluidFlowFromPosToDirectionFitOverride(flowing, level, source, sourceState, dir, target, targetState);
        }
        return air;
    }

    /** Whether the block holds a full source of an allowed fluid, the only fluid world gen places that needs plugging. */
    private static boolean isFluidSource(BlockState state) {
        var fluid = state.getFluidState();
        if (fluid.isEmpty() || !fluid.isSource()) return false;

        return FlowingFluids.config.isFluidAllowed(fluid);
    }

    /**
     * Places a block that blends in with the surroundings at a position fluid could flow into, without block updates:
     * netherrack in the nether, end stone in the end, deepslate below y 0, stone below sea level, and above it sandstone
     * in deserts, beaches and oceans, or mud elsewhere. Glowstone instead while debugging.
     */
    private static void fillBlock(final ChunkAccess chunk, BlockPos pos, int seaLevel) {

        BlockState blockState;
        //#if MC >= 26.4
        //$$ var biome = chunk.getBiome(pos.getX(), pos.getY(), pos.getZ());
        //#else
        // biomes are stored per 4x4x4 cell, so this takes quart coordinates, not block coordinates
        var biome = chunk.getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ()));
        //#endif
        if (FlowingFluids.debug_plugWithGlowstone) {
            blockState = Blocks.GLOWSTONE.defaultBlockState();
        } else if (biome.is(BiomeTags.IS_NETHER)) {
            blockState = Blocks.NETHERRACK.defaultBlockState();
        } else if (biome.is(BiomeTags.IS_END)) {
            blockState = Blocks.END_STONE.defaultBlockState();
        } else if (pos.getY() < 0) {
            blockState = Blocks.DEEPSLATE.defaultBlockState();
        } else if (pos.getY() < seaLevel) {
            blockState = Blocks.STONE.defaultBlockState();
        } else {
            if (biome.is(BiomeTags.HAS_VILLAGE_DESERT)
                    || biome.is(BiomeTags.IS_BEACH)
                    || biome.is(BiomeTags.IS_OCEAN)) {
                blockState = Blocks.SANDSTONE.defaultBlockState();
            } else {
                blockState = Blocks.MUD.defaultBlockState();
            }
        }
        if (FlowingFluids.config.announceWorldGenActions)
            FlowingFluids.info("placed block during world gen: " + blockState + " at /tp @s " +
                    pos.getX() + " " + pos.getY() + " " + pos.getZ());

        FlowingFluids.waterPluggedThisSession.incrementAndGet();
        if (PlugTimer.enabled) PlugTimer.plugs.increment();
        chunk.setBlockState(pos, blockState,
                //#if MC>=12105
                0 // no updates pls
                //#else
                //$$ false
                //#endif
        );
    }
}
