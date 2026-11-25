package ru.gravityforest.terrainmorph.core;

/** A loaded block's own chunk does not need a second lookup for each neighbor. */
public final class LoadedChunkNeighbor {
    private LoadedChunkNeighbor() { }

    public static boolean needsChunkCheck(int blockX, int blockZ, int adjacentX, int adjacentZ) {
        return (blockX >> 4) != (adjacentX >> 4) || (blockZ >> 4) != (adjacentZ >> 4);
    }
}
