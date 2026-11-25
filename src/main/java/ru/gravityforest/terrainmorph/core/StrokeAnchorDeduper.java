package ru.gravityforest.terrainmorph.core;

/**
 * De-duplicates identical cursor anchors AND faces before scheduling a simple
 * brush stroke.  Does not merge nearby anchors: doing that would change the
 * painted footprint, especially where the surface curves or crosses a wall.
 *
 * Packed BlockPos coordinates use all 64 bits, so a face cannot be safely
 * encoded by shifting them.  The face is compared as a separate value.
 * The table is local to one stroke and allocates nothing per candidate.
 */
public final class StrokeAnchorDeduper {
    private final long[] coordinates;
    private final byte[] faces;
    private final boolean[] occupied;
    private final int mask;
    private int size;

    public StrokeAnchorDeduper(int expected) {
        if (expected < 0 || expected > 1_000_000)
            throw new IllegalArgumentException("Expected anchor count out of range");
        int capacity = 16;
        while (capacity < Math.max(16L, expected * 2L)) capacity <<= 1;
        coordinates = new long[capacity];
        faces = new byte[capacity];
        occupied = new boolean[capacity];
        mask = capacity - 1;
    }

    private static int hash(long position, int face) {
        long key = position ^ (0x9e3779b97f4a7c15L * (face + 1));
        key ^= key >>> 33;
        key *= 0xff51afd7ed558ccdL;
        key ^= key >>> 33;
        key *= 0xc4ceb9fe1a85ec53L;
        return (int)(key ^ (key >>> 33));
    }

    /** @return true if this exact anchor/face combination is new. */
    public boolean add(long packedPosition, int face) {
        if (face < 0 || face > 5) throw new IllegalArgumentException("Invalid face");
        int i = hash(packedPosition, face) & mask;
        while (occupied[i]) {
            if (coordinates[i] == packedPosition && faces[i] == (byte)face) return false;
            i = (i + 1) & mask;
        }
        if (size == occupied.length)
            throw new IllegalStateException("More anchors than allocated capacity");
        occupied[i] = true;
        coordinates[i] = packedPosition;
        faces[i] = (byte)face;
        size++;
        return true;
    }

    public int size() { return size; }
}
