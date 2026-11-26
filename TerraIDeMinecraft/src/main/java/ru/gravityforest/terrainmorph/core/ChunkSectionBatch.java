package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;

/**
 * Reusable, memory-bounded grouping of already validated edits into 16³ sections.
 * A batch may only reorder writes whose outcomes are independent of write order.
 * It does NOT directly change a chunk: callers still invoke Minecraft's world
 * writer, so chunk height maps, lighting, listeners and persistence remain intact.
 */
public final class ChunkSectionBatch<V> {
    @FunctionalInterface
    public interface Writer<V> {
        void accept(long blockPosition, V expectedState);
    }

    private static final class Section {
        private long key;
        private long[] coordinates = new long[32];
        private Object[] values = new Object[32];
        private int size;

        private void prepare(long newKey) {
            key = newKey;
            size = 0;
        }
        private void add(long coordinate, Object expected) {
            if (size == coordinates.length) {
                int capacity = coordinates.length * 2;
                coordinates = java.util.Arrays.copyOf(coordinates, capacity);
                values = java.util.Arrays.copyOf(values, capacity);
            }
            coordinates[size] = coordinate;
            values[size] = expected;
            size++;
        }
        private void clearValues() {
            java.util.Arrays.fill(values, 0, size, null);
            size = 0;
        }
    }

    private final ArrayList<Section> sections = new ArrayList<>(12);
    // Open-addressed primitive index: section lookup stays constant-time instead
    // of comparing every previously visited section for every candidate block.
    // Generation marks avoid clearing the index on every small brush layer.
    private long[] indexKeys = new long[32];
    private int[] indexValues = new int[32];
    private int[] indexGenerations = new int[32];
    private int generation = 1;
    private int sectionCount;
    private int size;
    // One brush layer tends to add many consecutive coordinates from the
    // same 16^3 section. Bypass the hash lookup for these common runs.
    private Section hotSection;
    private long hotKey;

    private static int hash(long key) {
        key ^= key >>> 33;
        key *= 0xff51afd7ed558ccdL;
        key ^= key >>> 33;
        key *= 0xc4ceb9fe1a85ec53L;
        key ^= key >>> 33;
        return (int) key;
    }

    private int findSlot(long key) {
        int mask = indexKeys.length - 1;
        int slot = hash(key) & mask;
        while (indexGenerations[slot] == generation && indexKeys[slot] != key) {
            slot = (slot + 1) & mask;
        }
        return slot;
    }

    private void growIndex() {
        indexKeys = new long[indexKeys.length * 2];
        indexValues = new int[indexKeys.length];
        indexGenerations = new int[indexKeys.length];
        generation = 1;
        for (int i = 0; i < sectionCount; i++) {
            long key = sections.get(i).key;
            int slot = findSlot(key);
            indexGenerations[slot] = generation;
            indexKeys[slot] = key;
            indexValues[slot] = i;
        }
    }

    /** Coordinate ranges cover the standard Minecraft +/-30 million world border. */
    public static long sectionKey(int x, int y, int z) {
        long sx = (x >> 4) & 0x3fffffL;
        long sz = (z >> 4) & 0x3fffffL;
        long sy = (y >> 4) & 0xfffL;
        return (sx << 34) | (sz << 12) | sy;
    }

    public int size() { return size; }
    public int sections() { return sectionCount; }
    public boolean isEmpty() { return size == 0; }

    public void add(int x, int y, int z, long packedPosition, V expectedState) {
        if (expectedState == null) throw new IllegalArgumentException("expectedState");
        long key = sectionKey(x, y, z);
        if (hotSection != null && hotKey == key) {
            hotSection.add(packedPosition, expectedState);
            size++;
            return;
        }
        int slot = findSlot(key);
        if (indexGenerations[slot] == generation) {
            Section existing = sections.get(indexValues[slot]);
            existing.add(packedPosition, expectedState);
            hotSection = existing;
            hotKey = key;
            size++;
            return;
        }
        // Maintain a load factor <= 50%, including after long strokes with
        // unusually many sections. Insertion order of sections is unchanged.
        if ((sectionCount + 1) * 2 > indexKeys.length) {
            growIndex();
            slot = findSlot(key);
        }
        Section section;
        if (sectionCount < sections.size()) {
            section = sections.get(sectionCount);
        } else {
            section = new Section();
            sections.add(section);
        }
        section.prepare(key);
        section.add(packedPosition, expectedState);
        hotSection = section;
        hotKey = key;
        indexGenerations[slot] = generation;
        indexKeys[slot] = key;
        indexValues[slot] = sectionCount;
        sectionCount++;
        size++;
    }

    /**
     * Flush on the SERVER THREAD. Reset in finally so an exception cannot leave
     * stale queued edits that later execute in a different stroke.
     */
    @SuppressWarnings("unchecked")
    public void drain(Writer<? super V> writer) {
        try {
            for (int i = 0; i < sectionCount; i++) {
                Section section = sections.get(i);
                for (int j = 0; j < section.size; j++) {
                    writer.accept(section.coordinates[j], (V) section.values[j]);
                }
            }
        } finally {
            clear();
        }
    }

    public void clear() {
        for (int i = 0; i < sectionCount; i++) sections.get(i).clearValues();
        sectionCount = 0;
        size = 0;
        hotSection = null;
        if (++generation == 0) {
            java.util.Arrays.fill(indexGenerations, 0);
            generation = 1;
        }
    }
}
