package ru.gravityforest.terrainmorph.core;

import java.util.List;


public final class PalettePatchPreview {
    private PalettePatchPreview() { }

    public static int pick(int x, int z, List<Integer> shares, int patchSize, int seed, String terrain) {
        if (shares == null || shares.isEmpty()) return -1;
        int size = Math.clamp(patchSize, 4, 32);
        
        
        double xx = x, zz = z;
        if ("cliff".equals(terrain)) {xx *= 0.55; zz *= 1.45;}
        if ("shore".equals(terrain)) {xx *= 1.6; zz *= 0.65;}
        double broad = smoothNoise(xx / size, zz / size, seed);
        double detail = smoothNoise(xx / (size * 0.43), zz / (size * 0.43), seed + 1207);
        double grain = hash(x, z, seed + 499);
        double value = Math.clamp(0.68 * broad + 0.25 * detail + 0.07 * grain, 0, .999999);
        int total = 0;
        for (Integer share : shares) total += Math.max(0, share == null ? 0 : share);
        if (total == 0) return 0;
        int sum = 0;
        for (int i = 0; i < shares.size(); i++) {
            sum += Math.max(0, shares.get(i) == null ? 0 : shares.get(i));
            if (value < sum / (double)total) return i;
        }
        return shares.size() - 1;
    }

    /** Immutable prepared distribution; use for many samples of the same palette.
     *  Numerical boundaries match pick(...) exactly, including zero-weight entries. */
    public static final class Prepared {
        private final int[] cumulative;
        private final int total;
        private final int patchSize;
        private final int seed;
        private final String terrain;

        private Prepared(List<Integer> shares, int patchSize, int seed, String terrain) {
            this.cumulative = new int[shares == null ? 0 : shares.size()];
            int sum = 0;
            for (int i = 0; i < cumulative.length; i++) {
                Integer share = shares.get(i);
                sum += Math.max(0, share == null ? 0 : share);
                cumulative[i] = sum;
            }
            total = sum;
            this.patchSize = Math.clamp(patchSize, 4, 32);
            this.seed = seed;
            this.terrain = terrain;
        }

        public int pick(int x, int z) {
            if (cumulative.length == 0) return -1;
            if (total == 0) return 0;
            double xx = x, zz = z;
            if ("cliff".equals(terrain)) {xx *= 0.55; zz *= 1.45;}
            if ("shore".equals(terrain)) {xx *= 1.6; zz *= 0.65;}
            double broad = smoothNoise(xx / patchSize, zz / patchSize, seed);
            double detail = smoothNoise(xx / (patchSize * 0.43), zz / (patchSize * 0.43), seed + 1207);
            double grain = hash(x, z, seed + 499);
            double value = Math.clamp(0.68 * broad + 0.25 * detail + 0.07 * grain, 0, .999999);
            for (int i = 0; i < cumulative.length; i++) {
                if (value < cumulative[i] / (double)total) return i;
            }
            return cumulative.length - 1;
        }
    }

    public static Prepared prepare(List<Integer> shares, int patchSize, int seed, String terrain) {
        return new Prepared(shares, patchSize, seed, terrain);
    }

    private static double smoothNoise(double x, double z, int seed) {
        int ix = (int)Math.floor(x), iz = (int)Math.floor(z);
        double fx = x-ix, fz = z-iz;
        fx = fx*fx*(3-2*fx); fz = fz*fz*(3-2*fz);
        double a = mix(hash(ix,iz,seed),hash(ix+1,iz,seed),fx);
        double b = mix(hash(ix,iz+1,seed),hash(ix+1,iz+1,seed),fx);
        return mix(a,b,fz);
    }
    private static double mix(double a,double b,double t) {return a+(b-a)*t;}
    private static double hash(int x,int z,int seed) {
        long v = (long)x*0x9E3779B185EBCA87L ^ (long)z*0xC2B2AE3D27D4EB4FL ^ (long)seed*0x165667B19E3779F9L;
        v ^= v >>> 33; v *= 0xff51afd7ed558ccdL;
        v ^= v >>> 33; v *= 0xc4ceb9fe1a85ec53L;
        v ^= v >>> 33;
        return (v >>> 11) * 0x1.0p-53;
    }
}
