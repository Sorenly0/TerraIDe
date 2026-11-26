package ru.gravityforest.terrainmorph.core;

/** Stable, collision-free horizontal cache coordinates for short-lived nature observations. */
public final class NatureObservationKeys {
    private NatureObservationKeys() { }

    /** Includes all signed 32-bit x/z coordinates, including negative chunks. */
    public static long column(int x, int z) {
        return ((long) x << 32) | (z & 0xffff_ffffL);
    }

    /** Center of the 4x4 grid containing an X or Z coordinate. */
    public static int featureCenter(int position) {
        return Math.floorDiv(position, 4) * 4 + 2;
    }
}
