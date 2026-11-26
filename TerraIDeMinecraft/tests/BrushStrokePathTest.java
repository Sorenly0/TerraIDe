package ru.gravityforest.terrainmorph.core;

public final class BrushStrokePathTest {
    public static void main(String[] args) {
        for (int radius = 1; radius <= 16; radius++) {
            int reach = Math.max(4, radius * 2 + 2);
            if (!BrushStrokePath.connect(0, 64, 0, reach, 64, 0, radius))
                throw new AssertionError("Short movement should stay connected");
            if (BrushStrokePath.connect(0, 64, 0, reach + 1, 64, 0, radius))
                throw new AssertionError("Distant surfaces must not be bridged through air");
            if (BrushStrokePath.connect(0, 64, 0, 0, 64 + reach + 1, 0, radius))
                throw new AssertionError("Vertical terrain jump must break the sweep");
        }
        System.out.println("PASS: close brush points join; distant jumps never form sky bridges");
    }
}
