package ru.gravityforest.terrainmorph.core;

/** Separate input sampling from the blocks that can actually be repainted. */
public final class SurfaceSamplePolicy {
    private SurfaceSamplePolicy() { }

    public static boolean includeSample(boolean surfaceExposed, boolean includeInnerBlocks) {
        return surfaceExposed || includeInnerBlocks;
    }

    /** A moderate contribution from the block directly behind the surface. */
    public static int blendColor(int surface, int inside) {
        int red = (((surface >> 16) & 255) * 3 + ((inside >> 16) & 255)) / 4;
        int green = (((surface >> 8) & 255) * 3 + ((inside >> 8) & 255)) / 4;
        int blue = ((surface & 255) * 3 + (inside & 255)) / 4;
        return (red << 16) | (green << 8) | blue;
    }

    public static boolean canPaint(boolean surfaceExposed) {
        return surfaceExposed;
    }

    /** Leaves have a full block-sized brush surface even when not an opaque cube. */
    public static boolean brushSurface(boolean fullCube, boolean foliage) {
        return fullCube || foliage;
    }

    /** Adjacent leaves close the brush surface just like adjacent solid blocks. */
    public static boolean openNeighbor(boolean fullCube, boolean foliage, boolean fluidFree) {
        return fluidFree && !brushSurface(fullCube, foliage);
    }
}
