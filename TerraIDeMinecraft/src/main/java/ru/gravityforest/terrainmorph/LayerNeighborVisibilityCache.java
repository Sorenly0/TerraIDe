package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/**
 * Short-lived cache of the position-dependent "open neighbor" predicate.
 * A brush slice may test the same lateral voxel from four different centers.
 * Only lateral neighbors are cached: the face normal points outside the slice
 * and is usually checked once, so hashing it would slow down open surfaces.
 *
 * No state or world reference is retained. A collision merely recomputes the
 * predicate. Must reset before each synchronous layer because earlier layers
 * can modify block states and their collision shapes.
 */
final class LayerNeighborVisibilityCache {
    private static final int CAPACITY = 4096;
    private final long[] keys = new long[CAPACITY];
    private final int[] generations = new int[CAPACITY];
    private final boolean[] isOpen = new boolean[CAPACITY];
    // A lateral visibility probe has already read this neighbor's actual
    // BlockState. Reuse it when the capture reaches the same center, instead
    // of asking the WorldChunk for that position twice.
    private final BlockState[] observedStates = new BlockState[CAPACITY];
    private int generation = 1;
    private int entries;
    private int centerMissStreak;

    void reset() {
        entries = 0;
        centerMissStreak = 0;
        if (++generation == 0) {
            java.util.Arrays.fill(generations, 0);
            generation = 1;
        }
    }

    /**
     * Called for the main (paintable) sample of the capture. A layer with no
     * blocked faces has never cached lateral neighbors, so its common
     * exposed-surface path keeps a direct read with no hash lookup.
     *
     * A long run of cache misses also switches to direct reads until the
     * visibility scan encounters another buried/side-facing patch.
     */
    BlockState readCenter(ServerWorld world, BlockPos.Mutable pos, LoadedWorldChunkCache chunks) {
        if (entries == 0 || centerMissStreak >= 16) return chunks.read(world, pos);
        long key = BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ());
        int slot = slot(key);
        if (generations[slot] == generation && keys[slot] == key) {
            centerMissStreak = 0;
            return observedStates[slot];
        }
        centerMissStreak++;
        return chunks.read(world, pos);
    }

    private static int slot(long key) {
        long mixed = key ^ (key >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        mixed ^= mixed >>> 33;
        return (int) mixed & (CAPACITY - 1);
    }

    boolean open(ServerWorld world, BlockPos.Mutable pos, LoadedWorldChunkCache chunks) {
        long key = BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ());
        int slot = slot(key);
        if (generations[slot] == generation && keys[slot] == key)
            return isOpen[slot];
        BlockState state = chunks.read(world, pos);
        boolean open = state != null && (state.isAir() || SurfaceSampler.openBrushNeighbor(world, pos, state));
        if (generations[slot] != generation || keys[slot] != key) entries++;
        keys[slot] = key;
        isOpen[slot] = open;
        observedStates[slot] = state;
        generations[slot] = generation;
        centerMissStreak = 0;
        return open;
    }
}
