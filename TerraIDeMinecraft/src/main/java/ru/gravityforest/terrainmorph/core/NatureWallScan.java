package ru.gravityforest.terrainmorph.core;

/**
 * Allocation-free scan of exposed wall sections for the nature paint tools.
 * Geometry is independent of Minecraft world access, making it possible to
 * verify the exact former scan order and results in unit tests. The callback
 * does the authoritative loaded-chunk and block-shape checks.
 */
public final class NatureWallScan {
    // Old tangent traversal order: UP, DOWN, NORTH/SOUTH or EAST/WEST.
    private static final int[][] TANGENTS_X = {
            {0,1,0}, {0,-1,0}, {0,0,-1}, {0,0,1}
    };
    private static final int[][] TANGENTS_Z = {
            {0,1,0}, {0,-1,0}, {1,0,0}, {-1,0,0}
    };

    @FunctionalInterface
    public interface Probe {
        /** Checks that the inside and immediately outside blocks are loaded
         * and that the former is full and the latter is not. */
        boolean exposedWallPair(int x,int y,int z,int outerX,int outerY,int outerZ);
    }

    private NatureWallScan() { }

    /** Preserves the original n = +3..-3 and tangent order, including all
     * height bounds and the first successful n on each tangent. */
    public static double concavity(int cx,int cy,int cz, int fx,int fy,int fz,
                                   int bottomY,int topY, Probe probe) {
        if(probe==null)throw new IllegalArgumentException("probe");
        if ((fx==0 && fz==0) || Math.abs(fx)+Math.abs(fy)+Math.abs(fz)!=1)
            throw new IllegalArgumentException("Expected horizontal wall face");
        int[][] tangents = fx!=0 ? TANGENTS_X : TANGENTS_Z;
        int sum=0;
        int count=0;
        for(int[] offset:tangents) {
            int baseX=cx+2*offset[0];
            int baseY=cy+2*offset[1];
            int baseZ=cz+2*offset[2];
            for(int n=3;n>=-3;n--) {
                int x=baseX+fx*n,y=baseY+fy*n,z=baseZ+fz*n;
                int ox=x+fx,oy=y+fy,oz=z+fz;
                if(y<bottomY || y>topY || oy<bottomY || oy>topY)continue;
                if(probe.exposedWallPair(x,y,z,ox,oy,oz)) {
                    sum+=n;
                    count++;
                    break;
                }
            }
        }
        return count==0?0.0:Math.clamp((sum/(double)count)/3.0,-1.0,1.0);
    }
}
