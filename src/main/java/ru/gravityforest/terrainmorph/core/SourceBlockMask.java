package ru.gravityforest.terrainmorph.core;

import java.util.Set;

/** A single per-block mask, independent of each tool's output palette. */
public final class SourceBlockMask {
    public static final String ONLY = "custom";
    public static final String EXCLUDE = "exclude";

    private SourceBlockMask() { }

    /** True only when the source mode can reject a material. Used to move
     * eligibility checking ahead of expensive six-neighbor surface probes.
     * An empty custom/exclusion list is deliberately NOT restrictive. */
    public static boolean isSelective(String mode, Set<String> selected, String sourceMode) {
        if (ONLY.equals(mode) || EXCLUDE.equals(mode)) return !selected.isEmpty();
        return !(PaintMask.ALL.equals(mode) || PaintMask.SAME.equals(mode))
                || "terrain".equals(sourceMode);
    }

    public static boolean allows(String mode, Set<String> selected, String blockId) {
        // Both modes are unrestricted with an empty list. Only an explicit
        // nonempty list enables a restriction on original block types.
        if (selected.isEmpty() && (ONLY.equals(mode) || EXCLUDE.equals(mode))) return true;
        if (ONLY.equals(mode)) return selected.contains(blockId);
        if (EXCLUDE.equals(mode)) return !selected.contains(blockId);
        return MaskRules.source(mode, blockId); // Backward compatibility for commands and presets.
    }

    /** The two user-facing block masks supersede the legacy terrain-only source filter. */
    public static boolean allowsWithSource(String maskMode, Set<String> selected, String blockId,
                                           String sourceMode, boolean naturalBlock) {
        if (ONLY.equals(maskMode) || EXCLUDE.equals(maskMode))
            return allows(maskMode, selected, blockId);
        return allows(maskMode, selected, blockId)
                && (!"terrain".equals(sourceMode) || naturalBlock);
    }
}
