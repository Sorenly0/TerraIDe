package ru.gravityforest.terrainmorph.core;





public final class BrushPreviewGeometry {
    private BrushPreviewGeometry() { }
    public static final int SEGMENTS=96;
    private static final double[] COS=new double[SEGMENTS+1];
    private static final double[] SIN=new double[SEGMENTS+1];
    static {
        for(int i=0;i<=SEGMENTS;i++) {
            double radians=2*Math.PI*i/SEGMENTS;
            COS[i]=Math.cos(radians);
            SIN[i]=Math.sin(radians);
        }
    }

    public static double x(int segment,double radius) { return COS[segment]*radius; }
    public static double y(int segment,double radius) { return SIN[segment]*radius; }

    
    public static double smoothingFactor(double seconds) {
        return 1-Math.exp(-Math.clamp(seconds,0.0,0.08)*32.0);
    }
}
