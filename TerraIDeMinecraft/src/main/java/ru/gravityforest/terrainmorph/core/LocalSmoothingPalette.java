package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;





public final class LocalSmoothingPalette {
    private LocalSmoothingPalette() { }

    public static boolean useLocalOnly(String studioTool, RgbFilter.Operation fallback,
                                       boolean customDestination) {
        if (customDestination) return false;
        return switch (studioTool) {
            case "rgb_gaussian", "rgb_mean", "rgb_median",
                    "tonal_median", "tonal_erode", "tonal_dilate",
                    "tonal_open", "tonal_close" -> true;
            case "none" -> fallback == RgbFilter.Operation.GAUSSIAN
                    || fallback == RgbFilter.Operation.MEAN
                    || fallback == RgbFilter.Operation.MEDIAN
                    || fallback == RgbFilter.Operation.ERODE
                    || fallback == RgbFilter.Operation.DILATE
                    || fallback == RgbFilter.Operation.OPEN
                    || fallback == RgbFilter.Operation.CLOSE;
            default -> false;
        };
    }

    


    public static List<String> observedMaterials(RgbFilter.Grid grid, String[][] ids,
                                                  int row, int col, int radius,
                                                  int maxSlope, boolean square) {
        if (ids.length != grid.height() || radius < 1 || radius > 3)
            throw new IllegalArgumentException("Invalid palette grid or kernel");
        if (row < 0 || col < 0 || row >= grid.height() || col >= grid.width()
                || grid.rgb()[row][col] < 0) return List.of();
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        int baseHeight = grid.heights()[row][col];
        for (int dy=-radius; dy<=radius; dy++) for(int dx=-radius; dx<=radius; dx++) {
            if (!square && dx*dx+dy*dy > radius*radius) continue;
            int py=row+dy, px=col+dx;
            if (py<0 || px<0 || py>=grid.height() || px>=grid.width()
                    || grid.rgb()[py][px]<0
                    || Math.abs(grid.heights()[py][px]-baseHeight)>maxSlope) continue;
            if (ids[py] == null || ids[py].length != grid.width())
                throw new IllegalArgumentException("Ragged material grid");
            String id=ids[py][px];
            if(id!=null && !id.isBlank()) unique.add(id);
        }
        return new ArrayList<>(unique);
    }

    /**
     * Per-snapshot reusable candidate collector. Unlike observedMaterials(),
     * this does not allocate a LinkedHashSet, a list of identifiers and a
     * second list of candidates for each pixel in a large smoothing layer.
     * Duplicate IDs are removed in first-seen order, exactly as before.
     * The returned list is valid until the next call on this workspace.
     */
    public static final class CandidateWorkspace<T> {
        private String[] seen = new String[49];
        private final ArrayList<T> results = new ArrayList<>(49);

        public List<T> candidates(RgbFilter.Grid grid, String[][] ids, int row, int col,
                                  int radius, int maxSlope, boolean square,
                                  java.util.Map<String,T> catalog) {
            if (ids.length != grid.height() || radius < 1 || radius > 3)
                throw new IllegalArgumentException("Invalid palette grid or kernel");
            results.clear();
            if (row < 0 || col < 0 || row >= grid.height() || col >= grid.width()
                    || grid.rgb()[row][col] < 0) return results;
            int count = 0;
            int baseHeight = grid.heights()[row][col];
            try {
                for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++) {
                    if (!square && dx * dx + dy * dy > radius * radius) continue;
                    int py = row + dy, px = col + dx;
                    if (py < 0 || px < 0 || py >= grid.height() || px >= grid.width()
                            || grid.rgb()[py][px] < 0
                            || Math.abs(grid.heights()[py][px] - baseHeight) > maxSlope) continue;
                    if (ids[py] == null || ids[py].length != grid.width())
                        throw new IllegalArgumentException("Ragged material grid");
                    String id = ids[py][px];
                    if (id == null || id.isBlank()) continue;
                    boolean alreadySeen = false;
                    for (int i = 0; i < count; i++) {
                        if (seen[i].equals(id)) { alreadySeen = true; break; }
                    }
                    if (alreadySeen) continue;
                    if (count == seen.length) seen = java.util.Arrays.copyOf(seen, seen.length * 2);
                    seen[count++] = id;
                    T candidate = catalog.get(id);
                    if (candidate != null) results.add(candidate);
                }
                return results;
            } finally {
                java.util.Arrays.fill(seen, 0, count, null);
            }
        }
    }
}
