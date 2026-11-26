package ru.gravityforest.terrainmorph.core;


public final class BrushPlane {
    private BrushPlane() { }
    public record V3(int x, int y, int z) { }
    public static V3 at(V3 anchor, char normalAxis, int u, int v) {
        return switch (normalAxis) {
            case 'Y' -> new V3(anchor.x() + u, anchor.y(), anchor.z() + v);
            case 'Z' -> new V3(anchor.x() + u, anchor.y() + v, anchor.z());
            case 'X' -> new V3(anchor.x(), anchor.y() + v, anchor.z() + u);
            default -> throw new IllegalArgumentException("Axis must be X, Y or Z");
        };
    }
    public static boolean inDisk(int u, int v, int radius) {
        return u * u + v * v <= radius * radius;
    }
}
