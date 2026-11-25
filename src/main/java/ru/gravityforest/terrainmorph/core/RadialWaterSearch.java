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
}
