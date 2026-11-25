package ru.gravityforest.terrainmorph.core;

/**
 * Deterministic strength gate shared by the fast server brush and fallback.
 * The hash and floorMod are intentionally identical to the original rule.
 * Passing 100% no longer performs a 64-bit remainder per visited voxel; zero
 * strength can be rejected before any surface/mask scan is necessary.
 */
public final class BrushStrengthGate {
    private BrushStrengthGate() { }

    public static boolean allows(int x, int y, int z, int strength) {
        if (strength >= 100) return true;
        if (strength <= 0) return false;
        long hash = (x * 73428767L) ^ (y * 912931L) ^ (z * 3812015801L);
        return Math.floorMod(hash, 100) < strength;
    }
}
