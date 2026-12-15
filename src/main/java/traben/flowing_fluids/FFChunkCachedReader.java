package traben.flowing_fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/**
 * Short-lived block state reader for the fluid searches, which read many positions within a few neighbouring chunks.
 * <p>
 * {@link Level#getBlockState} looks up the chunk through the chunk source on every call, which has a noticeable fixed
 * cost on the server (thread check, profiler counter, small chunk cache). This reader performs the same chunk lookup
 * only when the position's chunk is not one of the four it holds, then reads straight from the chunk, which is
 * exactly what {@link Level#getBlockState} does after its lookup.
 * <p>
 * Only use this for the duration of a single search: it holds the chunks it read from.
 */
public final class FFChunkCachedReader {

    private final BlockGetter blockGetter;
    private final @Nullable Level level;

    // four entries, slot chosen by chunk x/z parity: any 2x2 group of chunks maps to distinct slots, so a search near a
    // chunk corner never evicts a chunk it is still using, as long as it stays within 16 blocks of its start.
    // a longer search (e.g. a narrow channel spanning 3+ chunks in a line) can still evict, which only costs a normal lookup
    private final long[] chunkKeys = new long[4];
    private final @Nullable LevelChunk[] chunks = new LevelChunk[4];

    /**
     * @param blockGetter what to read from, only a {@link Level} gets the chunk cached reads, anything else, such as a
     *                    world gen region, is read through as normal
     */
    public FFChunkCachedReader(BlockGetter blockGetter) {
        this.blockGetter = blockGetter;
        // only Level is known to read block states straight from its chunks, anything else is read through as normal,
        // as is everything when the setting is off
        this.level = FlowingFluids.config.chunkCachedSearchReads && blockGetter instanceof Level l ? l : null;
    }

    /**
     * The block state at a position, the same as {@code blockGetter.getBlockState(pos)}, but reading from one of the 4
     * held chunks when it contains the position.
     */
    public BlockState getBlockState(BlockPos pos) {
        final Level level = this.level;
        if (level == null) return blockGetter.getBlockState(pos);

        // matches Level#getBlockState
        if (level.isOutsideBuildHeight(pos)) return Blocks.VOID_AIR.defaultBlockState();

        final int chunkX = SectionPos.blockToSectionCoord(pos.getX());
        final int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
        final long key = ((long) chunkX & 0xFFFFFFFFL) | ((long) chunkZ << 32);

        final int slot = (chunkX & 1) | ((chunkZ & 1) << 1);
        LevelChunk chunk = chunks[slot];
        if (chunk == null || chunkKeys[slot] != key) {
            // same lookup as Level#getBlockState, including its chunk loading behaviour
            chunk = level.getChunk(chunkX, chunkZ);
            chunks[slot] = chunk;
            chunkKeys[slot] = key;
        }
        return chunk.getBlockState(pos);
    }
}
