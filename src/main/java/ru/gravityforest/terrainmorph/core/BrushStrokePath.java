package ru.gravityforest.terrainmorph.core;

/**
 * Avoid painting long straight tunnels when the cursor jumps between distant
 * terrain surfaces (for example across a ravine). Short movements are joined.
 */
public final class BrushStrokePath {
    private BrushStrokePath() { }

    public static boolean connect(int ax,int ay,int az,int bx,int by,int bz,int radius) {
        int reach = Math.max(4, 2 * Math.max(1,radius) + 2);
        long dx=(long)ax-bx, dy=(long)ay-by, dz=(long)az-bz;
        return dx*dx+dy*dy+dz*dz <= (long)reach*reach;
    }
}
