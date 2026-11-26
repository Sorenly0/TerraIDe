package ru.gravityforest.terrainmorph.client;

public final class EditorViewportRay {
    private EditorViewportRay() { }

    public static float localX(double guiX, EditorViewport.Area area) {
        if (area.width() <= 0) throw new IllegalArgumentException("Invalid viewport width");
        return (float) ((guiX - area.left()) * 2.0 / area.width() - 1.0);
    }

    public static float localY(double guiY, EditorViewport.Area area) {
        if (area.height() <= 0) throw new IllegalArgumentException("Invalid viewport height");
        return (float) (1.0 - (guiY - area.top()) * 2.0 / area.height());
    }

    public static float ndcX(double guiX, int guiWidth) {
        if (guiWidth <= 0) throw new IllegalArgumentException("Invalid GUI width");
        return (float) (guiX * 2.0 / guiWidth - 1.0);
    }

    public static float ndcY(double guiY, int guiHeight) {
        if (guiHeight <= 0) throw new IllegalArgumentException("Invalid GUI height");
        return (float) (1.0 - guiY * 2.0 / guiHeight);
    }
}
