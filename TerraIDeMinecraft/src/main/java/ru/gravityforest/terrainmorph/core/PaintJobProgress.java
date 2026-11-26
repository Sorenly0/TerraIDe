package ru.gravityforest.terrainmorph.core;

/** Percentages reflect completed server work; 100 is reserved for commit. */
public final class PaintJobProgress {
    private PaintJobProgress() { }
    public static int workingPercent(int completed, int total) {
        if(total<=0) return 0;
        return (int)Math.min(99L, Math.max(0L,(long)completed*100L/total));
    }
    public static int totalLayers(int points,int radius) {
        return Math.max(1,points*Math.max(1,2*radius+1));
    }
}
