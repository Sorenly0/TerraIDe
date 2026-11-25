package ru.gravityforest.terrainmorph.core;

/** Shared limits for the client-to-server transfer of one brush stroke. */
public final class PaintStrokeTransfer {
    private PaintStrokeTransfer() { }

    // A stroke may contain many stamps, but the edit history still has its own
    // independent bound on the number of actually changed blocks.
    public static final int MAX_STAMPS = 32_768;
    // 512 stamps occupy about 4.6 KB before packet framing; this reduces
    // scheduling/network overhead on long strokes without giant payloads.
    public static final int CHUNK_SIZE = 512;
    // Short strokes still send immediately; long strokes are spread across ticks
    // so hundreds of networking packets do not arrive in a single burst.
    public static final int MAX_PACKETS_PER_FLUSH = 32;

    public static int chunkEnd(int start, int count) {
        if (start < 0 || count < 0 || start > count || count > MAX_STAMPS)
            throw new IllegalArgumentException("Invalid paint stroke transfer range");
        return Math.min(count, start + CHUNK_SIZE);
    }

    public static int packetsFor(int stampCount) {
        if (stampCount < 0 || stampCount > MAX_STAMPS)
            throw new IllegalArgumentException("Invalid paint stroke size");
        return (stampCount + CHUNK_SIZE - 1) / CHUNK_SIZE;
    }
}
