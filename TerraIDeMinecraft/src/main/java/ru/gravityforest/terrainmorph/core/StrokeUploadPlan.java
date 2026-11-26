package ru.gravityforest.terrainmorph.core;

/** Keeps pre-release upload segments disjoint from the final committed segment. */
public final class StrokeUploadPlan {
    private StrokeUploadPlan() { }

    public static int nextFullChunkEnd(int uploaded, int recorded) {
        if (uploaded < 0 || recorded < uploaded || recorded > PaintStrokeTransfer.MAX_STAMPS)
            throw new IllegalArgumentException("Invalid uploaded stroke range");
        return recorded - uploaded >= PaintStrokeTransfer.CHUNK_SIZE
                ? uploaded + PaintStrokeTransfer.CHUNK_SIZE : uploaded;
    }

    /** Send a partial segment too; it must be validated near capture time. */
    public static int nextAvailableChunkEnd(int uploaded, int recorded) {
        return PaintStrokeTransfer.chunkEnd(uploaded,recorded);
    }

    public static int unsent(int uploaded, int recorded) {
        if (uploaded < 0 || recorded < uploaded || recorded > PaintStrokeTransfer.MAX_STAMPS)
            throw new IllegalArgumentException("Invalid uploaded stroke range");
        return recorded - uploaded;
    }
}
