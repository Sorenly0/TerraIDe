package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;

/** Reusable material/family grid with a sparse-clear path for captured slices. */
public final class StringGridWorkspace {
    private String[][] values;
    private int height;
    private int width;
    private int[] previousOffsets = new int[0];
    private int previousCount;
    // A full-grid caller can write any pixel. The following sparse caller
    // must clear the whole matrix once before switching to tracked writes.
    private boolean unknownWrites;

    public String[][] prepare(int newHeight, int newWidth) {
        checkDimensions(newHeight,newWidth);
        if (values == null || newHeight != height || newWidth != width) resize(newHeight,newWidth);
        else for (String[] row : values) Arrays.fill(row, null);
        previousCount = 0;
        unknownWrites = true;
        return values;
    }

    /**
     * Only the provided positions can be assigned during this capture. Their
     * offset list is borrowed by the scanner, so copy it before the next layer
     * mutates its workspace. All positions written by the previous layer are
     * cleared, including cells absent from the new capture.
     */
    public String[][] prepareTouched(int newHeight, int newWidth, int[] currentOffsets, int count) {
        checkDimensions(newHeight,newWidth);
        if (currentOffsets == null || count < 0 || count > currentOffsets.length)
            throw new IllegalArgumentException("Invalid sample offsets");
        if (values == null || newHeight != height || newWidth != width) resize(newHeight,newWidth);
        else if (unknownWrites || previousCount * 2 >= height * width) {
            for (String[] row : values) Arrays.fill(row, null);
        } else {
            for (int i = 0; i < previousCount; i++) {
                int offset = previousOffsets[i];
                values[offset / width][offset % width] = null;
            }
        }
        if (previousOffsets.length < count) previousOffsets = new int[Math.max(count,previousOffsets.length * 2 + 8)];
        System.arraycopy(currentOffsets,0,previousOffsets,0,count);
        previousCount = count;
        unknownWrites = false;
        return values;
    }

    private void resize(int newHeight, int newWidth) {
        height = newHeight;
        width = newWidth;
        values = new String[height][width];
        previousCount = 0;
        unknownWrites = false;
    }

    private static void checkDimensions(int height, int width) {
        if (height <= 0 || width <= 0)
            throw new IllegalArgumentException("Invalid material grid dimensions");
    }
}
