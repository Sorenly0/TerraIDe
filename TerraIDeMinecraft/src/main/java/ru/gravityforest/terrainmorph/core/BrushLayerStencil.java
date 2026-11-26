package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;

/**
 * Immutable per-stroke voxel footprints. A brush has the same shape at every
 * stamp, so evaluating BrushVolume.contains for every voxel in every stamp
 * wastes CPU. Coordinates are packed as (u << 16) | (v & 65535).
 */
public final class BrushLayerStencil {
    public record Layer(int halo, int[] packedUv, long[] occupancyRows) {
        public Layer(int halo, int[] packedUv) {
            this(halo, packedUv, occupancyRows(halo, packedUv));
        }
        public int size() { return packedUv.length; }

        // The real paint brushes fit in <=63 columns. Row bitmasks are
        // computed ONCE per immutable stencil and borrowed by the sparse
        // planner; they preserve the original row-major voxel order.
        private static long[] occupancyRows(int halo, int[] packedUv) {
            int side = halo * 2 + 1;
            if (halo < 0 || side > 63) return null;
            long[] rows = new long[side];
            for (int packed : packedUv) {
                int u = (packed >> 16) + halo;
                int v = (short) packed + halo;
                rows[v] |= 1L << u;
            }
            return rows;
        }
    }

    private final Layer[] layers;
    private final int radius;
    private static final Layer EMPTY_LAYER = new Layer(-1, new int[0]);
    private record Key(String shape, int radius, int secondaryRadius) { }
    // Legacy command/preview calls are not part of a PaintJob; reuse a bounded
    // stencil cache instead of rebuilding all slices for every layer.
    private static final java.util.Map<Key,BrushLayerStencil> LEGACY_CACHE =
            new java.util.LinkedHashMap<>(32,0.75f,true) {
                @Override protected boolean removeEldestEntry(java.util.Map.Entry<Key,BrushLayerStencil> entry) {
                    return size()>24;
                }
            };

    public static synchronized BrushLayerStencil cached(String shape,int radius,int secondaryRadius) {
        Key key=new Key(shape,radius,secondaryRadius);
        BrushLayerStencil result=LEGACY_CACHE.get(key);
        if(result==null) {
            result=new BrushLayerStencil(shape,radius,secondaryRadius);
            LEGACY_CACHE.put(key,result);
        }
        return result;
    }

    public BrushLayerStencil(String shape, int radius, int secondaryRadius) {
        if (radius < 1 || radius > 512) throw new IllegalArgumentException("radius");
        this.radius = radius;
        layers = new Layer[radius * 2 + 1];
        // All supported volumes are symmetric in normal. Box footprints are
        // independent of normal altogether. Their immutable UV/row arrays
        // can be shared, eliminating repeated geometry and storage.
        boolean box = "square".equals(shape) || "rectangle".equals(shape);
        for (int n = 0; n <= (box ? 0 : radius); n++) {
            int halo = BrushVolume.layerExtent(shape, radius, secondaryRadius, n);
            if (halo < 0) {
                layers[n + radius] = layers[radius - n] = EMPTY_LAYER;
                continue;
            }
            // A single primitive array replaces thousands of boxed Integers in large stencils.
            int[] packed = new int[Math.min(256, (2 * halo + 1) * (2 * halo + 1))];
            int count = 0;
            for (int v = -halo; v <= halo; v++) {
                for (int u = -halo; u <= halo; u++) {
                    if (!BrushVolume.contains(shape, u, v, n, radius, secondaryRadius)) continue;
                    if (count == packed.length) packed = Arrays.copyOf(packed, Math.max(8, count * 2));
                    packed[count++] = (u << 16) | (v & 0xFFFF);
                }
            }
            layers[n + radius] = layers[radius - n] = new Layer(halo, Arrays.copyOf(packed, count));
        }
        if (box) Arrays.fill(layers, layers[radius]);
    }

    public Layer layer(int normal) {
        if (normal < -radius || normal > radius) return EMPTY_LAYER;
        return layers[normal + radius];
    }

    public static int u(int packed) { return packed >> 16; }
    public static int v(int packed) { return (short)packed; }
}
