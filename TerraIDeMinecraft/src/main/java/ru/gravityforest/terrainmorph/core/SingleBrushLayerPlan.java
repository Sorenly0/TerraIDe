package ru.gravityforest.terrainmorph.core;

/** Row-wise exact preflight for ordinary and nature brushes. Never marks a voxel visited.
 * A caller still marks only loaded/eligible coordinates during application.
 */
public final class SingleBrushLayerPlan {
    public static final int DENSE = -1;
    private int[] offsets = new int[0];
    public int[] offsets() { return offsets; }

    /** Returns DENSE or the number of unvisited targets in original row order.
     * A cap-triggered clear can change membership during application, so the
     * optimized route is prohibited whenever such a clear is possible.
     */
    public int prepare(BrushLayerStencil.Layer layer, SectionVoxelVisitSet visited,
                       int ax, int ay, int az, int normal, int axis, int sign,
                       int minY, int maxY, int visitLimit) {
        long[] rows = layer.occupancyRows();
        if (rows == null || visited.size() == 0 || layer.size() < 32
                || (long)visited.size() + layer.size() > visitLimit) return DENSE;
        int halo = layer.halo(), side = 2 * halo + 1;
        int baseX = ax + (axis == 0 ? normal * sign : 0);
        int baseY = ay + (axis == 1 ? normal * sign : 0);
        int baseZ = az + (axis == 2 ? normal * sign : 0);
        // A mostly new layer should retain the direct path. A handful of
        // distributed probes quickly detects distant/disjoint stamps and
        // avoids building an unnecessary temporary list.
        int[] stencil = layer.packedUv();
        boolean anyCovered = false;
        for (int sample=0;sample<5;sample++) {
            int packed=stencil[(stencil.length-1)*sample/4];
            int u=packed>>16, v=(short)packed;
            if (visited.contains(baseX+(axis==0?0:u),baseY+(axis==1?0:v),
                    baseZ+(axis==0?u:axis==1?v:0))) { anyCovered=true; break; }
        }
        if (!anyCovered) return DENSE;
        if (offsets.length < layer.size()) offsets = new int[Math.max(layer.size(),offsets.length*2)];
        int count = 0;
        for (int row = 0; row < side; row++) {
            long bits = rows[row];
            if (bits == 0) continue;
            int v = row - halo;
            int y = baseY + (axis == 1 ? 0 : v);
            if (y < minY || y > maxY) continue;
            int first = Long.numberOfTrailingZeros(bits);
            int end = 64 - Long.numberOfLeadingZeros(bits);
            int u = first - halo;
            int x = baseX + (axis == 0 ? 0 : u);
            int z = baseZ + (axis == 0 ? u : axis == 1 ? v : 0);
            long covered = visited.visitedRowBits(x,y,z,end-first,axis==0) << first;
            bits &= ~covered;
            // Avoid spending time materializing a mostly new layer. The dense
            // path preserves the exact legacy order and membership checks.
            if (count + Long.bitCount(bits) > layer.size() * 2 / 3) return DENSE;
            while (bits != 0) {
                int col = Long.numberOfTrailingZeros(bits);
                offsets[count++] = ((col-halo) << 16) | (v & 65535);
                bits &= bits - 1;
            }
        }
        return count;
    }
}
