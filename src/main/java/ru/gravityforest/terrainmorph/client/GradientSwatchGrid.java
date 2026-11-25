package ru.gravityforest.terrainmorph.client;

/** Fits a readable grid of distinct selected materials into the HSV preview area. */
public final class GradientSwatchGrid {
    public record Layout(int columns, int rows) { }
    public record Cell(int x, int y, int width, int height) { }

    private GradientSwatchGrid() { }

    public static Layout layout(int width, int height, int count) {
        if (count <= 0 || width <= 0 || height <= 0) return new Layout(0, 0);
        int bestColumns = 1, bestRows = count, bestSize = -1, bestImbalance = Integer.MAX_VALUE;
        for (int columns = 1; columns <= count; columns++) {
            int rows = (count + columns - 1) / columns;
            int cellWidth = width / columns;
            int cellHeight = height / rows;
            if (cellWidth == 0 || cellHeight == 0) continue;
            int size = Math.min(cellWidth, cellHeight);
            int imbalance = Math.abs(cellWidth - cellHeight);
            if (size > bestSize || (size == bestSize && imbalance < bestImbalance)) {
                bestColumns = columns;
                bestRows = rows;
                bestSize = size;
                bestImbalance = imbalance;
            }
        }
        return new Layout(bestColumns, bestRows);
    }

    public static Cell cell(Layout layout, int width, int height, int index) {
        if (layout.columns() <= 0 || index < 0 || index >= layout.columns() * layout.rows())
            throw new IllegalArgumentException("Invalid swatch index");
        int column = index % layout.columns();
        int row = index / layout.columns();
        int left = column * width / layout.columns();
        int right = (column + 1) * width / layout.columns();
        int top = row * height / layout.rows();
        int bottom = (row + 1) * height / layout.rows();
        return new Cell(left, top, right - left, bottom - top);
    }
}
