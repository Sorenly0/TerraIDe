package ru.gravityforest.terrainmorph.core;





public final class GradientBezier {
    private GradientBezier() { }

    public static boolean valid(String mode) {
        return switch (mode) {
            case "linear", "soft", "ease_in", "ease_out", "ease_in_out" -> true;
            default -> false;
        };
    }

    public static double apply(double influence, String mode) {
        double clamped = Math.clamp(influence, 0.0, 1.0);
        if (!valid(mode) || mode.equals("linear") || clamped == 0.0 || clamped == 1.0)
            return clamped;
        
        double distance = 1.0 - clamped;
        double[] points = switch (mode) {
            case "soft" -> new double[]{0.25, 0.10, 0.25, 1.0};
            case "ease_in" -> new double[]{0.42, 0.0, 1.0, 1.0};
            case "ease_out" -> new double[]{0.0, 0.0, 0.58, 1.0};
            case "ease_in_out" -> new double[]{0.42, 0.0, 0.58, 1.0};
            default -> new double[]{0.0, 0.0, 1.0, 1.0};
        };
        return 1.0 - cubicBezier(distance, points[0], points[1], points[2], points[3]);
    }

    public static double cubicBezier(double x, double x1, double y1, double x2, double y2) {
        if (!(x1 >= 0 && x1 <= 1 && x2 >= 0 && x2 <= 1))
            throw new IllegalArgumentException("Bezier x control points must be between 0 and 1");
        double clamped = Math.clamp(x, 0.0, 1.0);
        if (clamped == 0.0 || clamped == 1.0) return clamped;
        double lo = 0.0, hi = 1.0;
        
        for (int i = 0; i < 28; i++) {
            double t = (lo + hi) * 0.5;
            if (coordinate(t, x1, x2) < clamped) lo = t;
            else hi = t;
        }
        return Math.clamp(coordinate((lo + hi)*0.5, y1, y2), 0.0, 1.0);
    }

    private static double coordinate(double t, double a, double b) {
        double u=1.0-t;
        return 3.0*u*u*t*a + 3.0*u*t*t*b + t*t*t;
    }
}
