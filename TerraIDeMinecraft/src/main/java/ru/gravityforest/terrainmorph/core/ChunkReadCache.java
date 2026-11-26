package ru.gravityforest.terrainmorph.core;

/**
 * Small direct-mapped cache for chunk-loaded checks during a single layer scan.
 * Reset it before every layer, since chunk loading may change between ticks.
 * No cache lookup may load or generate a chunk.
 */
public final class ChunkReadCache {
    @FunctionalInterface public interface Probe { boolean isLoaded(int chunkX, int chunkZ); }
    private static final int CAPACITY = 256;
    private final long[] chunkKeys = new long[CAPACITY];
    private final int[] generations = new int[CAPACITY];
    private final boolean[] loaded = new boolean[CAPACITY];
    private int generation = 1;
    private int occupied;

    public void reset() {
        occupied = 0;
        if (++generation == 0) {
            java.util.Arrays.fill(generations, 0);
            generation = 1;
        }
    }

    public boolean isLoaded(int x, int z, Probe probe) {
        int chunkX = x >> 4, chunkZ = z >> 4;
        long key = ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
        // Linear probing retains the result for colliding chunk keys instead
        // of evicting one of them on every neighbor read. A bounded load factor
        // avoids long probe chains in exceptionally large selections.
        long mixed = key ^ (key >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        mixed ^= mixed >>> 33;
        int slot = (int) mixed & (CAPACITY - 1);
        while (generations[slot] == generation) {
            if (chunkKeys[slot] == key) return loaded[slot];
            slot = (slot + 1) & (CAPACITY - 1);
        }
        boolean result = probe.isLoaded(chunkX, chunkZ);
        if (occupied < CAPACITY * 3 / 4) {
            chunkKeys[slot] = key;
            loaded[slot] = result;
            generations[slot] = generation;
            occupied++;
        }
        return result;
    }
}
