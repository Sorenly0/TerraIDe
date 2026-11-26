package ru.gravityforest.terrainmorph.core;


public final class ChromaSteps {
    private ChromaSteps() { }
    public static int next(int current, int[] palette, boolean increase) {
        return new PreparedColorSteps(palette).chroma(current,increase);
    }
}
