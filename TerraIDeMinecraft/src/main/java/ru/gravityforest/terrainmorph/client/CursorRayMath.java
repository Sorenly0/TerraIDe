package ru.gravityforest.terrainmorph.client;


public final class CursorRayMath {
    private CursorRayMath() { }

    public record Ray(double x, double y, double z) { }

    
    public static double rayLengthForDepth(double forwardDepth,double forwardCosine,double maxDistance) {
        if(!Double.isFinite(forwardDepth) || !Double.isFinite(forwardCosine) || !Double.isFinite(maxDistance)
                || forwardDepth<=0 || forwardCosine<=0.025 || maxDistance<=0)return 0;
        return Math.min(maxDistance,forwardDepth/forwardCosine+1.5);
    }

    public static Ray cameraDirection(double mouseX, double mouseY, int guiWidth, int guiHeight,
                                      double verticalFovDegrees) {
        if (guiWidth <= 0 || guiHeight <= 0 || !Double.isFinite(mouseX) || !Double.isFinite(mouseY)) {
            throw new IllegalArgumentException("Invalid viewport or cursor");
        }
        double fov = Math.toRadians(Math.clamp(verticalFovDegrees, 20.0, 150.0));
        double extent = Math.tan(fov * 0.5);
        double aspect = (double) guiWidth / guiHeight;
        double x = (2.0 * mouseX / guiWidth - 1.0) * aspect * extent;
        double y = (1.0 - 2.0 * mouseY / guiHeight) * extent;
        double inverse = 1.0 / Math.sqrt(x*x + y*y + 1.0);
        return new Ray(x * inverse, y * inverse, -inverse);
    }
}
