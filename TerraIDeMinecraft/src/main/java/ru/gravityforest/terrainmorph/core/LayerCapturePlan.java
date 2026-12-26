package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;

/**
 * Stroke-local sparse capture planner.  Its epoch maps keep repeated layers
 * from clearing an entire square matrix just to discover a thin new strip.
 * Every plan is consumed synchronously, before the next layer changes the world.
 */
public final class LayerCapturePlan {
    public static final int DENSE = 0;
    public static final int SKIP = 1;
    public static final int SPARSE = 2;

    private int side;
    private int[] freshEpoch;
    private int[] haloEpoch;
    private int[] difference;
    private int[] compact;
    private int[] freshUv;
    private long[] freshRows;
    private long[] coveredRows;
    private int generation;
    private int compactLength;
    private int examined;
    private int newCount;

    public int[] compactUv() { return compact; }
    public int compactLength() { return compactLength; }
    public int examined() { return examined; }
    public int newCount() { return newCount; }

    /** Only valid after a SPARSE prepare. */
    public boolean isFresh(int u, int v, int halo) {
        return freshEpoch[(v + halo) * side + u + halo] == generation;
    }

    /**
     * Coordinates follow BrushLayerStencil (axis 0=X, 1=Y, 2=Z).
     * An influence radius is conservative and includes every filter dependency.
     */
    /** Fast route for immutable stencils: their row occupancy bits are built
     * only once per brush, not for every slice of every stamp. */
    public int prepare(BrushLayerStencil.Layer layer, int ax, int ay, int az,
                       int normal, int axis, int sign, int minY, int maxY,
                       int influence, boolean preserveCenter,
                       LayerPaintCoverage.Visited painted) {
        return prepareInternal(layer.packedUv(), layer.halo(), layer.occupancyRows(),
                ax,ay,az,normal,axis,sign,minY,maxY,influence,preserveCenter,painted);
    }

    public int prepare(int[] uv, int halo, int ax, int ay, int az,
                       int normal, int axis, int sign, int minY, int maxY,
                       int influence, boolean preserveCenter,
                       LayerPaintCoverage.Visited painted) {
        return prepareInternal(uv,halo,null,ax,ay,az,normal,axis,sign,
                minY,maxY,influence,preserveCenter,painted);
    }

    private int prepareInternal(int[] uv, int halo, long[] stencilRows,
                       int ax, int ay, int az,
                       int normal, int axis, int sign, int minY, int maxY,
                       int influence, boolean preserveCenter,
                       LayerPaintCoverage.Visited painted) {
        if (uv == null || painted == null || halo < 0 || axis < 0 || axis > 2
                || (sign != 1 && sign != -1))
            throw new IllegalArgumentException("geometry/painted");
        compactLength = 0;
        examined = 0;
        newCount = 0;
        if (uv.length == 0 || minY > maxY) return SKIP;
        if (influence < 0 || influence >= halo && influence != 0)
            return LayerPaintCoverage.fullyCovered(uv,ax,ay,az,normal,axis,sign,
                    minY,maxY,painted) ? SKIP : DENSE;

        // A sphere changes width at almost every slice. Epochs identify the
        // current slice even when its stride changes, so only grow storage.
        side = 2 * halo + 1;
        if (freshEpoch == null || freshEpoch.length < side * side) {
            freshEpoch = new int[side * side];
            haloEpoch = new int[side * side];
            generation = 0;
        }
        if (compact == null || compact.length < uv.length) {
            compact = new int[uv.length];
            freshUv = new int[uv.length];
        }
        if (++generation == 0) {
            Arrays.fill(freshEpoch, 0);
            Arrays.fill(haloEpoch, 0);
            generation = 1;
        }

        int freshLimit = Math.max(1, uv.length * 2 / 3);
        // Alternate opposing edges: most fresh stamps reach the dense cutoff
        // without ever initializing or traversing the halo work buffers.
        for (int i = 0; i < uv.length; i++) {
            int packed = uv[(i & 1) == 0 ? uv.length - 1 - (i >> 1) : i >> 1];
            int u = packed >> 16, v = (short) packed;
            int x = ax, y = ay, z = az;
            switch (axis) {
                case 0 -> { x += normal * sign; y += v; z += u; }
                case 1 -> { x += u; y += normal * sign; z += v; }
                case 2 -> { x += u; y += v; z += normal * sign; }
                default -> throw new AssertionError();
            }
            examined++;
            if (y < minY || y > maxY || painted.contains(x,y,z)) continue;
            freshEpoch[(v + halo) * side + u + halo] = generation;
            freshUv[newCount++] = packed;
            if (newCount > freshLimit) return DENSE;
        }
        if (newCount == 0) return SKIP;
        // Fast 64-bit row rasterizer for the actual 3D brush range. Unlike
        // a 2D difference map, this never clears or prefix-scans side²
        // integers. Unlike per-voxel dilation, its cost depends on the number
        // of occupied ROWS and radius, not newCount * radius².
        // The caller's immutable stencil also permits emitting compact UV
        // directly in row-major order without scanning every old voxel.
        if (stencilRows != null && side <= 63) {
            if (freshRows == null || freshRows.length < side) {
                freshRows = new long[side];
                coveredRows = new long[side];
            } else {
                Arrays.fill(freshRows, 0, side, 0L);
                Arrays.fill(coveredRows, 0, side, 0L);
            }
            for (int i = 0; i < newCount; i++) {
                int packed = freshUv[i];
                freshRows[(short) packed + halo] |= 1L << ((packed >> 16) + halo);
            }
            long rowMask = (1L << side) - 1L;
            for (int row = 0; row < side; row++) {
                long freshBits = freshRows[row];
                if (freshBits == 0L) continue;
                if (influence == 0) {
                    coveredRows[row] = freshBits;
                } else {
                    long expanded = freshBits;
                    for (int shift = 1; shift <= influence; shift++)
                        expanded |= (freshBits << shift) | (freshBits >>> shift);
                    expanded &= rowMask;
                    int top = Math.max(0,row-influence);
                    int bottom = Math.min(side-1,row+influence);
                    for (int destination = top; destination <= bottom; destination++)
                        coveredRows[destination] |= expanded;
                }
            }
            if (preserveCenter) coveredRows[halo] |= 1L << halo;
            for (int row = 0; row < side; row++) {
                long bits = coveredRows[row] & stencilRows[row];
                while (bits != 0L) {
                    int col = Long.numberOfTrailingZeros(bits);
                    compact[compactLength++] = ((col-halo) << 16) | ((row-halo) & 65535);
                    bits &= bits-1;
                }
            }
            if (influence != 0 && compactLength * 5L >= uv.length * 4L) {
                compactLength = 0;
                return DENSE;
            }
            return SPARSE;
        }

        if (influence == 0) {
            for (int packed : uv) {
                int u = packed >> 16, v = (short) packed;
                if (freshEpoch[(v + halo) * side + u + halo] == generation
                        || preserveCenter && u == 0 && v == 0)
                    compact[compactLength++] = packed;
            }
            return SPARSE;
        }

        int diameter = 2 * influence + 1;
        // Tiny fresh strips are cheaper to dilate directly. Avoids the O(side²)
        // difference-array clearing and prefix scan on these common layers.
        // Integer epochs also avoid zero-filling the coverage map each capture.
        boolean direct = (long) newCount * diameter * diameter < (long) side * side;
        int stride = side + 1;
        if (direct) {
            for (int i=0;i<newCount;i++) {
                int packed=freshUv[i];
                int u = (packed >> 16) + halo, v = (short) packed + halo;
                int l = Math.max(0, u - influence), r = Math.min(side - 1, u + influence);
                int t = Math.max(0, v - influence), b = Math.min(side - 1, v + influence);
                for (int row = t; row <= b; row++) {
                    int start = row * side;
                    for (int col = l; col <= r; col++) haloEpoch[start + col] = generation;
                }
            }
            if (preserveCenter) haloEpoch[halo * side + halo] = generation;
        } else {
            int length = (side + 1) * (side + 1);
            if (difference == null || difference.length < length) difference = new int[length];
            else Arrays.fill(difference, 0, length, 0);
            for (int i=0;i<newCount;i++) {
                int packed=freshUv[i];
                int u = (packed >> 16) + halo, v = (short) packed + halo;
                int l = Math.max(0, u - influence), r = Math.min(side - 1, u + influence);
                int t = Math.max(0, v - influence), b = Math.min(side - 1, v + influence);
                difference[t * stride + l]++;
                difference[t * stride + r + 1]--;
                difference[(b + 1) * stride + l]--;
                difference[(b + 1) * stride + r + 1]++;
            }
            if (preserveCenter) {
                int center = halo * stride + halo;
                difference[center]++;
                difference[center + 1]--;
                difference[center + stride]--;
                difference[center + stride + 1]++;
            }
            for (int row = 0; row < side; row++) {
                for (int col = 0; col < side; col++) {
                    int index = row * stride + col;
                    int value = difference[index]
                            + (row == 0 ? 0 : difference[index - stride])
                            + (col == 0 ? 0 : difference[index - 1])
                            - (row == 0 || col == 0 ? 0 : difference[index - stride - 1]);
                    difference[index] = value;
                }
            }
        }
        for (int packed : uv) {
            int u = (packed >> 16) + halo, v = (short) packed + halo;
            boolean needed = direct ? haloEpoch[v * side + u] == generation
                    : difference[v * stride + u] > 0;
            if (needed) compact[compactLength++] = packed;
        }
        if (compactLength * 5L >= uv.length * 4L) {
            compactLength = 0;
            return DENSE;
        }
        return SPARSE;
    }
}
