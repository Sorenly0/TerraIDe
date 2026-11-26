package ru.gravityforest.terrainmorph.core;

public final class BrushVolume {
    private BrushVolume() { }

    public static int halfV(String shape, int radius, int secondaryRadius) {
        return BrushFootprint.halfV(shape, radius, secondaryRadius);
    }

    public static boolean contains(String shape, int u, int v, int n,
                                   int radius, int secondaryRadius) {
        if (!BrushFootprint.valid(shape) || radius < 1 || secondaryRadius < 1) return false;
        int vertical = halfV(shape, radius, secondaryRadius);
        if (Math.abs(u) > radius || Math.abs(v) > vertical || Math.abs(n) > radius) return false;
        return switch (shape) {
            case "circle", "oval" -> {
                double du = (double)u / radius;
                double dv = (double)v / vertical;
                double dn = (double)n / radius;
                yield du * du + dv * dv + dn * dn <= 1.0000001;
            }
            case "diamond" -> {
                double du = Math.abs(u) / (double)radius;
                double dv = Math.abs(v) / (double)vertical;
                double dn = Math.abs(n) / (double)radius;
                yield du + dv + dn <= 1.0000001;
            }
            case "square", "rectangle" -> true;
            default -> false;
        };
    }

    public static int layerExtent(String shape, int radius, int secondRadius, int normal) {
        if (!BrushFootprint.valid(shape) || radius < 1 || secondRadius < 1
                || Math.abs(normal) > radius) return -1;
        int vertical=halfV(shape,radius,secondRadius);
        if ("square".equals(shape) || "rectangle".equals(shape))
            return Math.max(radius,vertical);
        if ("diamond".equals(shape)) {
            double section = Math.max(0.0, 1.0 - Math.abs(normal) / (double)radius);
            int horizontalExtent = Math.max(0, (int)Math.ceil(radius * section - 1.0e-9));
            int verticalExtent = Math.max(0, (int)Math.ceil(vertical * section - 1.0e-9));
            return Math.max(horizontalExtent, verticalExtent);
        }
        double section=Math.sqrt(Math.max(0.0,1.0-(double)normal*normal/(radius*radius)));
        return Math.max((int)Math.floor(radius*section),
                (int)Math.floor(vertical*section));
    }

    public static int nearOffset(int slopeTolerance) {
        return Math.max(0,slopeTolerance);
    }

    public static int farOffset(int slopeTolerance,int depth) {
        return -Math.max(0,slopeTolerance)-Math.max(1,depth)+1;
    }

    public static int thickness(int slopeTolerance,int depth) {
        return nearOffset(slopeTolerance)-farOffset(slopeTolerance,depth)+1;
    }
}
