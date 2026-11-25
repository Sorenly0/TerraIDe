package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Short-lived cache of ALREADY LOADED chunks for paint and history operations.
 * Never generates chunks; callers must clear it after each paint batch or
 * history command to avoid retaining WorldChunk references between ticks.
 */
final class LoadedWorldChunkCache {
    // A batch can revisit the same horizontal chunk through several Y
    // sections. Cache a bounded number of chunks for this drain only.
    // A generation reset invalidates entries without reallocation.
    private static final int CAPACITY = 128;
    private final long[] keys = new long[CAPACITY];
    private final int[] generations = new int[CAPACITY];
    private final WorldChunk[] chunks = new WorldChunk[CAPACITY];
    // A chunk needs only one save mark per synchronous batch; all individual
    // block positions still require client update notifications.
    private final boolean[] markedDirty = new boolean[CAPACITY];
    private final int[] usedSlots = new int[CAPACITY];
    private int generation = 1;
    private int occupied;
    // Consecutive block writes usually remain in the same chunk. Save the
    // hash/probe work for every subsequent read, including chunks beyond the
    // bounded index's capacity. Never retain this reference across ticks.
    private boolean hotValid;
    private long hotKey;
    private WorldChunk hotChunk;
    private int hotSlot = -1;
    private boolean hotDirty;
    private int directWriteCounter;
    private long sampledWriteNanos;
    private long sampledNotifyNanos;
    private int sampledWrites;
    private int successfulDirectWrites;

    /** Timing samples deliberately survive clear(): it releases chunk references,
     * not the profiling data for the active paint job. */
    boolean shouldSampleDirectWrite() { return (directWriteCounter++ & 63) == 0; }
    void directWriteSucceeded() { successfulDirectWrites++; }
    void recordDirectWriteSample(long chunkWriteNs, long notifyNs) {
        sampledWriteNanos += Math.max(0L,chunkWriteNs);
        sampledNotifyNanos += Math.max(0L,notifyNs);
        sampledWrites++;
    }
    int sampledWrites() { return sampledWrites; }
    long estimatedChunkWriteNanos() { return sampledWrites == 0 ? 0 : sampledWriteNanos * successfulDirectWrites / sampledWrites; }
    long estimatedNotifyNanos() { return sampledWrites == 0 ? 0 : sampledNotifyNanos * successfulDirectWrites / sampledWrites; }

    void clear() {
        // Unlike a layer's primitive cache, this holds live world objects:
        // release those references after *every* drain, including errors.
        for (int i = 0; i < occupied; i++) {
            int slot = usedSlots[i];
            chunks[slot] = null;
            markedDirty[slot] = false;
        }
        occupied = 0;
        hotValid = false;
        hotChunk = null;
        hotSlot = -1;
        hotDirty = false;
        if (++generation == 0) {
            java.util.Arrays.fill(generations, 0);
            generation = 1;
        }
    }

    private static int slot(long key) {
        long mixed = key ^ (key >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        mixed ^= mixed >>> 33;
        return (int) mixed & (CAPACITY - 1);
    }

    WorldChunk get(ServerWorld world, int cx, int cz) {
        long key = ((long) cx << 32) | (cz & 0xffff_ffffL);
        if (hotValid && hotKey == key) return hotChunk;
        int index = slot(key);
        while (generations[index] == generation) {
            if (keys[index] == key) {
                rememberHot(key, chunks[index], index);
                return chunks[index];
            }
            index = (index + 1) & (CAPACITY - 1);
        }
        WorldChunk loaded = null;
        // Never load or generate chunks when painting. Cache misses are
        // resolved only on the server thread and only within this drain.
        if (world.isChunkLoaded(cx, cz)) {
            Chunk chunk = world.getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk instanceof WorldChunk worldChunk) loaded = worldChunk;
        }
        int cachedSlot = -1;
        if (occupied < CAPACITY * 3 / 4) {
            keys[index] = key;
            chunks[index] = loaded;
            markedDirty[index] = false;
            generations[index] = generation;
            usedSlots[occupied++] = index;
            cachedSlot = index;
        }
        rememberHot(key, loaded, cachedSlot);
        return loaded;
    }

    private void rememberHot(long key, WorldChunk chunk, int cachedSlot) {
        hotValid = true;
        hotKey = key;
        hotChunk = chunk;
        hotSlot = cachedSlot;
        hotDirty = cachedSlot >= 0 && markedDirty[cachedSlot];
    }

    /**
     * Mark a directly edited chunk dirty only once per cache lifetime. The
     * just-read chunk is normally the hot entry, so there is no second hash
     * lookup on the write path. Overflowed chunks get a one-entry dirty memo;
     * nonconsecutive overflow accesses still mark saving conservatively.
     */
    void markDirtyOnce(int cx, int cz, WorldChunk chunk) {
        long key = ((long) cx << 32) | (cz & 0xffff_ffffL);
        if (hotValid && hotKey == key && hotChunk == chunk) {
            if (!hotDirty) {
                chunk.markNeedsSaving();
                hotDirty = true;
                if (hotSlot >= 0) markedDirty[hotSlot] = true;
            }
            return;
        }
        int index = slot(key);
        while (generations[index] == generation) {
            if (keys[index] == key && chunks[index] == chunk) {
                if (!markedDirty[index]) {
                    chunk.markNeedsSaving();
                    markedDirty[index] = true;
                }
                return;
            }
            index = (index + 1) & (CAPACITY - 1);
        }
        // An overflowed cache entry was deliberately not retained.
        chunk.markNeedsSaving();
    }

    /** Read from a known loaded chunk, without resolving it through the
     *  world/chunk manager for every block. Null means unavailable, never
     *  an air state and never permission to create the chunk. */
    BlockState read(ServerWorld world, BlockPos pos) {
        WorldChunk chunk = get(world, pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }
}
