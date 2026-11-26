package ru.gravityforest.terrainmorph.client;

/** Common horizontal perspective scale for the native and fallback viewport paths. */
public final class EditorViewportProjection {
    private EditorViewportProjection() { }

    public static float horizontalScale(float verticalScale, int width, int height) {
        if (width <= 0 || height <= 0 || !Float.isFinite(verticalScale)) {
            throw new IllegalArgumentException("Invalid viewport projection");
        }
        return (float) (verticalScale * ((double) height / width));
    }
}
