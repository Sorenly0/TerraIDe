package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;

/**
 * Reusable color/depth matrices for one paint job. The caller must consume each
 * layer before preparing the next; no previous layer may retain the arrays.
 */
public final class LayerMatrixCache {
    private int side;
    private boolean previousSeparateSamples;
    private int[][] rgb;
    private int[][] samples;
    private int[][] behind;
    private int[][] heights;

    public void prepare(int requestedSide, boolean separateSamples) {
        if (requestedSide < 1) throw new IllegalArgumentException("Positive side required");
        if (side != requestedSide) {
            side = requestedSide;
            rgb = new int[side][side];
            behind = new int[side][side];
            heights = new int[side][side];
        }
        for (int[] row : rgb) Arrays.fill(row, -1);
        for (int[] row : heights) Arrays.fill(row, 0);
        if (separateSamples) {
            for (int[] row : behind) Arrays.fill(row, -1);
            samples = behind;
        } else {
            samples = rgb;
        }
        previousSeparateSamples = separateSamples;
    }

    /**
     * A layer's scanner writes only touched cells. Instead of zeroing all
     * 33x33 matrix entries for a thin, overlapping brush slice, clear only
     * the pixels from the preceding capture. The scanner supplies every
     * previously assigned pixel exactly once; full prepare() remains available
     * for other callers and for size/mode transitions.
     */
    public void prepareTouched(int requestedSide, boolean separateSamples,
                               int[] touched, int touchedCount) {
        if (requestedSide < 1 || touchedCount < 0 || touchedCount > touched.length)
            throw new IllegalArgumentException("Invalid layer workspace");
        if (side != requestedSide || previousSeparateSamples != separateSamples) {
            prepare(requestedSide,separateSamples);
            return;
        }
        for (int i = 0; i < touchedCount; i++) {
            int offset = touched[i];
            int row = offset / side, col = offset % side;
            rgb[row][col] = -1;
            heights[row][col] = 0;
            if (separateSamples) behind[row][col] = -1;
        }
        samples = separateSamples ? behind : rgb;
    }

    public int[][] rgb() { return rgb; }
    public int[][] samples() { return samples; }
    public int[][] heights() { return heights; }
    public int side() { return side; }
}
