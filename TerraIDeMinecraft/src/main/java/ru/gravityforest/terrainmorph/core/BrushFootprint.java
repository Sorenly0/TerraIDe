package ru.gravityforest.terrainmorph.core;




public final class BrushFootprint {
    private BrushFootprint() { }

    public static boolean valid(String shape) {
        return "circle".equals(shape) || "oval".equals(shape) || "square".equals(shape)
                || "rectangle".equals(shape) || "diamond".equals(shape);
    }

    public static boolean needsSecondRadius(String shape) {
        return "oval".equals(shape) || "rectangle".equals(shape) || "diamond".equals(shape);
    }

    public static int halfV(String shape, int primaryRadius, int secondaryRadius) {
        return needsSecondRadius(shape) ? secondaryRadius : primaryRadius;
    }

    public static boolean contains(String shape, int u, int v, int primaryRadius, int secondaryRadius) {
        if (primaryRadius < 1 || secondaryRadius < 1 || !valid(shape)) return false;
        int ry = halfV(shape, primaryRadius, secondaryRadius);
        if (Math.abs(u) > primaryRadius || Math.abs(v) > ry) return false;
        return switch (shape) {
            case "circle", "oval" -> {
                double du = (double)u / primaryRadius;
                double dv = (double)v / ry;
                yield du * du + dv * dv <= 1.0000001;
            }
            case "diamond" -> {
                double du = Math.abs(u) / (double)primaryRadius;
                double dv = Math.abs(v) / (double)ry;
                yield du + dv <= 1.0000001;
            }
            case "square", "rectangle" -> true;
            default -> false;
        };
    }

    
    public static double influence(String shape, int u, int v, int primaryRadius, int secondaryRadius) {
        if(!valid(shape) || primaryRadius < 1 || secondaryRadius < 1)return 0;
        double a=Math.abs(u)/(primaryRadius+.5);
        double b=Math.abs(v)/(halfV(shape,primaryRadius,secondaryRadius)+.5);
        double distance=switch(shape){
            case "circle", "oval" -> Math.hypot(a,b);
            case "diamond" -> a + b;
            default -> Math.max(a,b);
        };
        return Math.clamp(1.0-distance,0,1);
    }

    
    public static double u(String shape, int index, int count, int primaryRadius, int secondaryRadius) {
        double t = (double)Math.floorMod(index, count) / count;
        if ("circle".equals(shape) || "oval".equals(shape))
            return (primaryRadius + .5) * Math.cos(2 * Math.PI * t);
        if ("diamond".equals(shape)) return (primaryRadius+.5) * diamondU(t);
        return (primaryRadius + .5) * squareU(t);
    }

    public static double v(String shape, int index, int count, int primaryRadius, int secondaryRadius) {
        double t = (double)Math.floorMod(index, count) / count;
        int ry = halfV(shape,primaryRadius,secondaryRadius);
        if ("circle".equals(shape) || "oval".equals(shape))
            return (ry + .5) * Math.sin(2 * Math.PI * t);
        if ("diamond".equals(shape)) return (primaryRadius+.5) * diamondV(t);
        return (ry + .5) * squareV(t);
    }

    private static double squareU(double t) {
        double s=t*4;
        if(s<1)return 1-2*s;
        if(s<2)return -1;
        if(s<3)return -1+2*(s-2);
        return 1;
    }
    private static double squareV(double t) {
        double s=t*4;
        if(s<1)return -1;
        if(s<2)return -1+2*(s-1);
        if(s<3)return 1;
        return 1-2*(s-3);
    }
    private static double diamondU(double t) {
        double s=t*4;
        if(s<1)return 1-s;
        if(s<2)return -(s-1);
        if(s<3)return -1+(s-2);
        return s-3;
    }
    private static double diamondV(double t) {
        double s=t*4;
        if(s<1)return s;
        if(s<2)return 2-s;
        if(s<3)return -(s-2);
        return -1+(s-3);
    }
}
