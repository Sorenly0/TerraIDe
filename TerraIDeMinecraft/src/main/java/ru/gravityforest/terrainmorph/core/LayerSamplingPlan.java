package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;

/**
 * Reusable conservative sample mask for a partially overlapping 3D brush
 * slice. For each voxel not yet painted, include its entire rectangular
 * dependency halo in the slice. A 2D difference array builds the union in
 * O(voxels + side^2), independent of the filter radius.
 *
 * A false result asks the caller to capture every sample, retaining a cheap
 * fallback on fresh stamps and high-coverage layers. Not thread-safe; one
 * instance is owned by one server-side paint job.
 */
public final class LayerSamplingPlan {
    private int[][] difference;
    private boolean[][] required;
    private int side;

    public boolean[][] required() { return required; }

    /**
     * axis 0=X, 1=Y, 2=Z. Coordinates match BrushLayerStencil exactly.
     * minY/maxY are world bounds intersected with the optional height mask.
     */
    public boolean prepare(int[] uv, int halo, int ax, int ay, int az,
                           int normal, int axis, int sign, int minY, int maxY,
                           int influence, boolean preserveCenter,
                           LayerPaintCoverage.Visited painted) {
        if (painted == null || influence <= 0 || influence >= halo || axis < 0 || axis > 2
                || (sign != 1 && sign != -1) || halo < 1 || uv.length == 0)
            return false;
        int wanted = 2 * halo + 1;
        if (side != wanted) {
            side = wanted;
            difference = new int[side + 1][side + 1];
            required = new boolean[side][side];
        }
        for (int[] row : difference) Arrays.fill(row, 0);
        int newVoxels = 0;
        // Reject low-overlap stamps before the prefix pass. There is no point
        // building a sparse sample map for an almost completely new layer.
        int freshLimit = Math.max(1, uv.length * 2 / 3);
        for (int packed : uv) {
            int u = packed >> 16, v = (short) packed;
            int x = ax, y = ay, z = az;
            switch (axis) {
                case 0 -> { x += normal * sign; y += v; z += u; }
                case 1 -> { x += u; y += normal * sign; z += v; }
                case 2 -> { x += u; y += v; z += normal * sign; }
                default -> throw new AssertionError();
            }
            if (y < minY || y > maxY || painted.contains(x, y, z)) continue;
            if (++newVoxels > freshLimit) return false;
            int left = Math.max(0, u + halo - influence);
            int right = Math.min(side - 1, u + halo + influence);
            int top = Math.max(0, v + halo - influence);
            int bottom = Math.min(side - 1, v + halo + influence);
            difference[top][left]++;
            difference[top][right + 1]--;
            difference[bottom + 1][left]--;
            difference[bottom + 1][right + 1]++;
        }
        if (newVoxels == 0) return false;
        if (preserveCenter) {
            int c = halo;
            difference[c][c]++;
            difference[c][c + 1]--;
            difference[c + 1][c]--;
            difference[c + 1][c + 1]++;
        }
        // Prefix sum in-place; remember how many stencil cells actually need
        // a read, rather than counting unused cells outside a circular shape.
        int covered = 0;
        for (int y = 0; y < side; y++) {
            int[] row = difference[y];
            for (int x = 0; x < side; x++) {
                int value = row[x] + (y == 0 ? 0 : difference[y - 1][x])
                        + (x == 0 ? 0 : row[x - 1])
                        - (y == 0 || x == 0 ? 0 : difference[y - 1][x - 1]);
                row[x] = value;
                required[y][x] = value > 0;
            }
        }
        for (int packed : uv)
            if (required[(short) packed + halo][(packed >> 16) + halo]) covered++;
        // A near-full capture is cheaper without a second per-voxel mask check.
        return covered * 5 < uv.length * 4;
    }
}
