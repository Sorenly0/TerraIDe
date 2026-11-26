package ru.gravityforest.terrainmorph.core;

/**
 * Job-local memo of expensive RGB-to-Lab conversion. Different source blocks
 * may be matched against the same filtered target color, so a palette/source
 * match cache alone cannot avoid this conversion. Only immutable color values
 * live here; world state and block references are never retained.
 *
 * Direct mapping bounds memory and makes collisions harmless: they merely
 * force an exact recomputation. Owned by one synchronous server paint job.
 */
public final class RgbLabMemo {
    private static final int CAPACITY = 2048;
    private final int[] keys = new int[CAPACITY];
    private final ColorScience.Lab[] values = new ColorScience.Lab[CAPACITY];

    public ColorScience.Lab get(int rgb) {
        int mixed = rgb ^ (rgb >>> 13);
        mixed *= 0x9e3779b9;
        mixed ^= mixed >>> 16;
        int slot = mixed & (CAPACITY - 1);
        ColorScience.Lab cached = values[slot];
        if (cached != null && keys[slot] == rgb) return cached;
        ColorScience.Lab converted = ColorScience.toLab(rgb);
        keys[slot] = rgb;
        values[slot] = converted;
        return converted;
    }
}
