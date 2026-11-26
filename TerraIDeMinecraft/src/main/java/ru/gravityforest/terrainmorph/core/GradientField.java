package ru.gravityforest.terrainmorph.core;




public final class GradientField {
    private GradientField() { }
    public static double radial(int x, int y, int radius) {
        if (radius < 1) throw new IllegalArgumentException("radius");
        return Math.clamp(1.0 - Math.hypot(x, y) / (radius + 0.5), 0.0, 1.0);
    }
    
    public static double merge(double previous, double added, boolean continueGradient) {
        if (!continueGradient) return Math.clamp(added, 0, 1);
        double a = Math.clamp(previous, 0, 1);
        double b = Math.clamp(added, 0, 1);
        double k = 0.26;
        double h = Math.max(k - Math.abs(a - b), 0.0) / k;
        return Math.clamp(Math.max(a, b) + h * h * k * 0.25, 0.0, 1.0);
    }
    public static int paletteIndex(double influence, int stops) {
        if (stops < 2) throw new IllegalArgumentException("at least two stops");
        return Math.clamp((int) Math.round((1.0 - Math.clamp(influence, 0, 1)) * (stops - 1)), 0, stops - 1);
    }
}
