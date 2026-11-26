package ru.gravityforest.terrainmorph.client;

/** Computes the independent 3D backing resolution, not the GUI or output rectangle. */
public final class EditorViewportResolution {
    private EditorViewportResolution() { }

    public static int scaled(int fullPixels, float scale) {
        if (fullPixels < 64 || !Float.isFinite(scale) || scale < 0.5f || scale > 1.0f) {
            throw new IllegalArgumentException("Invalid 3D viewport size/scale");
        }
        return Math.max(64, Math.round(fullPixels * scale));
    }

    public static float nextScale(float current) {
        return current > 0.99f ? 0.75f : current > 0.70f ? 0.5f : 1.0f;
    }
}
