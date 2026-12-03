package traben.flowing_fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PlugWaterFeature {

    private static final Direction[] dirs = {
            Direction.NORTH,
            Direction.SOUTH,
            Direction.EAST,
            Direction.WEST,
            Direction.DOWN
    };

    public static Set<BlockPos> findBlocks(ChunkAccess chunkAccess, int x1, int y1, int z1, int x2, int y2, int z2) {
        BlockPos.MutableBlockPos mutableBlockPos = new BlockPos.MutableBlockPos();

        var set = new HashSet<BlockPos>();
        int minSectionY;
        int maxSectionY; // exclusive

        //#if MC > 1.21
        minSectionY = chunkAccess.getMinSectionY();
        maxSectionY = chunkAccess.getMaxSectionY() + 1; // getMaxSectionY() is inclusive, without +1 the top section was skipped
        //#else
        //$$ minSectionY = chunkAccess.getMinSection();
        //$$ maxSectionY = chunkAccess.getMaxSection(); // already exclusive
        //#endif

        final var chunkPos = chunkAccess.getPos();
        final int originX = chunkPos.getMinBlockX();
        final int originZ = chunkPos.getMinBlockZ();

        for (int i = minSectionY; i < maxSectionY; ++i) {
            LevelChunkSection levelChunkSection = chunkAccess.getSection(chunkAccess.getSectionIndexFromSectionY(i));
            // air only sections can't hold fluid, skip the palette scan
            if (levelChunkSection.hasOnlyAir()) continue;
            if (levelChunkSection.maybeHas(PlugWaterFeature::isFluidSource)) {
                final int originY = SectionPos.sectionToBlockCoord(i);
                for (int y = y1; y < y2; ++y) {
                    for (int z = z1; z < z2; ++z) {
                        for (int x = x1; x < x2; ++x) {
                            BlockState blockState = levelChunkSection.getBlockState(x, y, z);
                            if (isFluidSource(blockState)) {
                                set.add(mutableBlockPos.set(originX + x, originY + y, originZ + z).immutable());
                            }
                        }
                    }
                }
            }
        }
        return set;

    }

    public static void processChunk(LevelAccessor level, ChunkPos chunk, ChunkAccess chunkAccess) {
        int cx = chunk.getMinBlockX() >> 4;
        int cz = chunk.getMinBlockZ() >> 4;

        boolean hasXNeg = level.hasChunk(cx - 1, cz);
        boolean hasXPos = level.hasChunk(cx + 1, cz);
        boolean hasZNeg = level.hasChunk(cx, cz - 1);
        boolean hasZPos = level.hasChunk(cx, cz + 1);

        Set<BlockPos> set = findBlocks(chunkAccess, 0, 0, 0, 16, 16, 16);
        if (hasXNeg)
            set.addAll(findBlocks(level.getChunk(cx - 1, cz), 15, 0, 0, 16, 16, 16));
        if (hasXPos)
            set.addAll(findBlocks(level.getChunk(cx + 1, cz), 0, 0, 0, 1, 16, 16));
        if (hasZNeg)
            set.addAll(findBlocks(level.getChunk(cx, cz - 1), 0, 0, 15, 16, 16, 16));
        if (hasZPos)
            set.addAll(findBlocks(level.getChunk(cx, cz + 1), 0, 0, 0, 16, 16, 1));

        if (set.isEmpty())
            return;

        int minx = chunk.getMinBlockX();
        int minz = chunk.getMinBlockZ();
        int maxx = chunk.getMaxBlockX();
        int maxz = chunk.getMaxBlockZ();

        BlockPos.MutableBlockPos mutableBlockPos = new BlockPos.MutableBlockPos();
        int sea = FFFluidUtils.seaLevel(level) - 5;

        List<BlockPos> toFill = new ArrayList<>(dirs.length);
        for (BlockPos blockPos : set) {
            boolean neighbourWater = false;
            toFill.clear();
            for (Direction dir : dirs) {
                mutableBlockPos.setWithOffset(blockPos, dir);
                final int x = mutableBlockPos.getX();
                final int z = mutableBlockPos.getZ();
                if (x < minx || x > maxx || z < minz || z > maxz || set.contains(mutableBlockPos)) {
                    neighbourWater = true; // or is testing from chunk edge, in which case we force the plug even if it's a lone block
                    continue;
                }

                BlockState blockState = chunkAccess.getBlockState(mutableBlockPos);
                if (blockState.isAir() && blockState.getFluidState().isEmpty()) {
                    toFill.add(mutableBlockPos.immutable());
                }
            }
            if (neighbourWater) {
                for (BlockPos fillPos : toFill) {
                    fillBlock(chunkAccess, fillPos, sea);
                }
            }
        }

    }

    private static boolean isFluidSource(BlockState state) {
        var fluid = state.getFluidState();
        if (fluid.isEmpty() || !fluid.isSource()) return false;

        return FlowingFluids.config.isFluidAllowed(fluid);
    }

    private static void fillBlock(final ChunkAccess chunk, BlockPos pos, int seaLevel) {

        BlockState blockState;
        var biome = chunk.getNoiseBiome(pos.getX(), pos.getY(), pos.getZ());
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

        FlowingFluids.waterPluggedThisSession++;
        chunk.setBlockState(pos, blockState,
                //#if MC>=12105
                0 // no updates pls
                //#else
                //$$ false
                //#endif
        );
    }
}
