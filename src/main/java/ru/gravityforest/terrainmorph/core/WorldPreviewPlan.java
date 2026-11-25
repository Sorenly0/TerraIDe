package ru.gravityforest.terrainmorph.core;


public final class WorldPreviewPlan {
    private WorldPreviewPlan() { }

    public static final int MAX_VISIBLE_CELLS = 256;

    
    public static int stride(int radius, int budget) {
        int diameter = 2 * Math.max(1, radius) + 1;
        int sideBudget = Math.max(1, (int)Math.floor(Math.sqrt(Math.max(1,budget))));
        return Math.max(1, (diameter + sideBudget - 1) / sideBudget);
    }

    /** First coordinate in [-radius, radius] divisible by stride.
     * This preserves the old origin-anchored sampling, including negative coordinates.
     */
    public static int firstSampleCoordinate(int radius, int stride) {
        if (radius < 0 || stride < 1) throw new IllegalArgumentException("radius/stride");
        int first = -radius;
        return first + Math.floorMod(-first, stride);
    }

    public static boolean sampleCell(int du, int dv, int radius, int stride) {
        return du * du + dv * dv <= radius * radius
                && Math.floorMod(du + radius, stride) == 0
                && Math.floorMod(dv + radius, stride) == 0;
    }

    public static boolean paintableSurface(boolean loaded, boolean solid, boolean exposed,
                                            boolean sourceAllowed, boolean heightAllowed) {
        return loaded && solid && exposed && sourceAllowed && heightAllowed;
    }
}
