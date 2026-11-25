package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;
import java.util.Objects;

/**
 * An owned, world-independent filter input. No borrowed capture arrays or
 * Minecraft objects are allowed in the worker closure. A result can be used
 * only when the new capture matches these exact inputs.
 */
public final class DenseFilterRequest {
    private final RgbFilter.Grid grid;
    private final String[][] families;
    private final RgbFilter.Operation rgb;
    private final TonalNeighborhood.Mode tonal;
    private final int radius,strength,slope;
    private final boolean square;

    private DenseFilterRequest(RgbFilter.Grid source,String[][] family,
                               RgbFilter.Operation rgb,TonalNeighborhood.Mode tonal,
                               int radius,int strength,int slope,boolean square) {
        grid=new RgbFilter.Grid(RgbFilter.copy(source.rgb()),RgbFilter.copy(source.heights()));
        if(family==null)families=null;
        else {
            families=new String[family.length][];
            for(int y=0;y<family.length;y++)families[y]=family[y].clone();
        }
        this.rgb=rgb;this.tonal=tonal;this.radius=radius;
        this.strength=strength;this.slope=slope;this.square=square;
    }
    public static DenseFilterRequest rgb(RgbFilter.Grid grid,RgbFilter.Operation operation,
                                        int radius,int strength,int slope,boolean square) {
        return new DenseFilterRequest(grid,null,Objects.requireNonNull(operation),null,radius,strength,slope,square);
    }
    public static DenseFilterRequest tonal(RgbFilter.Grid grid,String[][] families,TonalNeighborhood.Mode mode,
                                          int radius,int strength,int slope,boolean square) {
        return new DenseFilterRequest(grid,Objects.requireNonNull(families),null,Objects.requireNonNull(mode),radius,strength,slope,square);
    }
    public boolean needsFamilies() {return tonal!=null;}
    public boolean matches(RgbFilter.Grid fresh,String[][] currentFamilies) {
        return Arrays.deepEquals(grid.rgb(),fresh.rgb())
                && Arrays.deepEquals(grid.heights(),fresh.heights())
                && Arrays.deepEquals(families,currentFamilies);
    }
    public int[][] compute() {
        return tonal==null ? RgbFilter.applySequential(grid,rgb,radius,strength,slope,square)
                : TonalNeighborhood.applySequential(grid,families,tonal,radius,slope,strength,square);
    }
}
