package ru.gravityforest.terrainmorph.core;

/** World-write flags used consistently for paint, undo and redo. */
public final class NeighborUpdatePolicy {
    // Values match net.minecraft.block.Block on Minecraft 1.21.10.
    private static final int NOTIFY_NEIGHBORS = 1;
    private static final int NOTIFY_LISTENERS = 2;
    private static final int FORCE_STATE = 16;
    private static final int SKIP_DROPS = 32;
    private static final int SKIP_BLOCK_ADDED_CALLBACK = 512;

    private NeighborUpdatePolicy() { }

    /**
     * When preserving surroundings, do not perform either neighbor notifications
     * OR shape/survival checks triggered by setBlockState.  NOTIFY_LISTENERS is
     * mandatory to keep the client and server synchronized.  Avoid block-added
     * callbacks and replacement drops in this strict, editor-only write path.
     * It does not suppress independent game ticks or changes by other mods.
     */
    public static int flags(boolean affectOtherBlocks) {
        return affectOtherBlocks
                ? NOTIFY_NEIGHBORS | NOTIFY_LISTENERS
                : NOTIFY_LISTENERS | FORCE_STATE | SKIP_DROPS | SKIP_BLOCK_ADDED_CALLBACK;
    }

    public static boolean sendsNeighborUpdates(int flags) {
        return (flags & NOTIFY_NEIGHBORS) != 0;
    }

    public static boolean runsNeighborShapeChecks(int flags) {
        return (flags & FORCE_STATE) == 0;
    }
}
