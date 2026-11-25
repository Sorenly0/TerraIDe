package ru.gravityforest.terrainmorph.core;

/**
 * Per-preview memo for terrain surface height probes. A nature preview queries
 * the same neighbouring column for both slope and concavity and often again
 * for the next footprint cell. The lookup is keyed by (x,y,z), not just (x,z),
 * because the search window is relative to the current block height.
 *
 * Lifetime: one collect() pass, never across world updates/chunk unloads.
 */
public final class WorldPreviewHeightCache {
    @FunctionalInterface public interface Probe {
        int scan(int x, int y, int z);
    }

    private long[] keys = new long[128];
    private int[] values = new int[128];
    private byte[] occupied = new byte[128];
    private int size;

    private static long pack(int x, int y, int z) {
        return (((long) x & 0x3ffffffL) << 38)
                | (((long) z & 0x3ffffffL) << 12) | (y & 0xfffL);
    }

    private static int hash(long key) {
        key ^= key >>> 33;
        key *= 0xff51afd7ed558ccdL;
        key ^= key >>> 33;
        key *= 0xc4ceb9fe1a85ec53L;
        key ^= key >>> 33;
        return (int) key;
    }

    private void grow() {
        long[] oldKeys = keys;
        int[] oldValues = values;
        byte[] oldOccupied = occupied;
        int capacity = keys.length << 1;
        keys = new long[capacity];
        values = new int[capacity];
        occupied = new byte[capacity];
        int mask = capacity - 1;
        for (int i = 0; i < oldKeys.length; i++) {
            if (oldOccupied[i] == 0) continue;
            int slot = hash(oldKeys[i]) & mask;
            while (occupied[slot] != 0) slot = (slot + 1) & mask;
            occupied[slot] = 1;
            keys[slot] = oldKeys[i];
            values[slot] = oldValues[i];
        }
    }

    public int get(int x, int y, int z, Probe probe) {
        long key = pack(x,y,z);
        int mask = keys.length - 1;
        int slot = hash(key) & mask;
        while (occupied[slot] != 0) {
            if (keys[slot] == key) return values[slot];
            slot = (slot + 1) & mask;
        }
        int height = probe.scan(x,y,z);
        if ((size + 1) * 2 >= keys.length) {
            grow();
            mask = keys.length - 1;
            slot = hash(key) & mask;
            while (occupied[slot] != 0) slot = (slot + 1) & mask;
        }
        occupied[slot] = 1;
        keys[slot] = key;
        values[slot] = height;
        size++;
        return height;
    }

    public int size() { return size; }
}
