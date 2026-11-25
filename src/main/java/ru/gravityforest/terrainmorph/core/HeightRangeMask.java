package ru.gravityforest.terrainmorph.core;

/** Optional inclusive world-Y limit shared by every painting tool. */
public final class HeightRangeMask {
    private HeightRangeMask() { }

    public static boolean allows(boolean enabled, int minY, int maxY, int y) {
        return !enabled || (y >= minY && y <= maxY);
    }
}
