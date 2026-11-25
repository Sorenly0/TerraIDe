package ru.gravityforest.terrainmorph.core;

/**
 * No-I/O preflight for a brush layer which cannot paint previously changed
 * voxels again. Returning true guarantees the layer has no new targets, even
 * if the world surface and the source mask would otherwise be eligible.
 *
 * Call only for non-gradient, non-nature paint jobs with a net-change journal.
 * Stencil geometry is transformed exactly as in the layer capture hot loop.
 */
public final class LayerPaintCoverage {
    @FunctionalInterface
    public interface Visited {
        boolean contains(int x, int y, int z);
    }

    private LayerPaintCoverage() { }

    /** axis: 0=X, 1=Y, 2=Z; sign: +1 or -1. */
    public static boolean fullyCovered(int[] uv, int ax, int ay, int az, int normal,
                                       int axis, int sign, int minY, int maxY,
                                       Visited visited) {
        if (visited == null || axis < 0 || axis > 2 || (sign != 1 && sign != -1))
            throw new IllegalArgumentException("geometry/visited");
        // Probe alternating sides of the stencil first. During a moving
        // brush stroke, new voxels usually appear at one boundary; this makes
        // partially uncovered layers fail fast whichever way the cursor moves.
        for (int i = 0; i < uv.length; i++) {
            int packed = uv[(i & 1) == 0 ? uv.length - 1 - (i >> 1) : (i >> 1)];
            int u = packed >> 16;
            int v = (short) packed;
            int x = ax, y = ay, z = az;
            switch (axis) {
                case 0 -> { x += normal * sign; y += v; z += u; }
                case 1 -> { x += u; y += normal * sign; z += v; }
                case 2 -> { x += u; y += v; z += normal * sign; }
                default -> throw new AssertionError();
            }
            // Out-of-world voxels can never be paint targets.
            if (y >= minY && y <= maxY && !visited.contains(x, y, z)) return false;
        }
        return true;
    }
}
