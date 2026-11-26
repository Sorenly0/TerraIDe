package ru.gravityforest.terrainmorph.client;


public final class EditorLookMath {
    private EditorLookMath() { }

    public static double vanillaFactor(double sensitivity) {
        double s = Math.clamp(sensitivity, 0.0, 1.0) * 0.6 + 0.2;
        return s * s * s * 8.0;
    }

    
    public static double cursorDelta(double guiDelta, double guiScale, double sensitivity) {
        return guiDelta * Math.max(1.0, guiScale) * vanillaFactor(sensitivity);
    }
}
