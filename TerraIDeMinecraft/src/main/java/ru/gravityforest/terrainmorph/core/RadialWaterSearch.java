package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.Comparator;

/** Nearest water column within the original radius-four circle. */
public final class RadialWaterSearch {
    @FunctionalInterface public interface Column { boolean hasWater(int dx,int dz); }
    private record Offset(int x,int z,int distanceSquared,double proximity) {}
    private static final Offset[] OFFSETS;
    static {
        var offsets=new ArrayList<Offset>(49);
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            int d=x*x+z*z;
            if(d<=16)offsets.add(new Offset(x,z,d,1.0-Math.sqrt(d)/5.0));
        }
        offsets.sort(Comparator.comparingInt(Offset::distanceSquared));
        OFFSETS=offsets.toArray(Offset[]::new);
    }
    private RadialWaterSearch(){}
    public static double nearest(Column column){
        for(Offset o:OFFSETS)if(column.hasWater(o.x(),o.z()))return o.proximity();
        return 0.0;
    }

    @FunctionalInterface public interface Probe {
        boolean hasWater(int x, int surfaceY, int z);
    }

    /** One synchronous preview or server layer. Adjacent footprints share most of their
     * 9x9 search area. Check all coordinates because the vertical window
     * moves with the surface and a slot can wrap on either horizontal axis. */
    public static final class Preview {
        private final Probe probe;
        private final int[] xs = new int[256], ys = new int[256], zs = new int[256];
        private final byte[] results = new byte[256];

        public Preview(Probe probe) { this.probe = probe; }

        /** Terrain and chunk availability can change between captures. */
        public void reset() { java.util.Arrays.fill(results, (byte)0); }

        public double nearest(int x, int y, int z) {
            for (Offset offset : OFFSETS) {
                int px = x + offset.x(), pz = z + offset.z();
                int slot = (px & 15) | ((pz & 15) << 4);
                if (results[slot] == 0 || xs[slot] != px || ys[slot] != y || zs[slot] != pz) {
                    results[slot] = (byte)(probe.hasWater(px,y,pz) ? 1 : -1);
                    xs[slot] = px;
                    ys[slot] = y;
                    zs[slot] = pz;
                }
                if (results[slot] > 0) return offset.proximity();
            }
            return 0.0;
        }
    }
}
