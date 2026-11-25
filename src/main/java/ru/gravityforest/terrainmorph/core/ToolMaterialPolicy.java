package ru.gravityforest.terrainmorph.core;

import java.util.Set;

/** Replacement materials depend on the type of tool rather than a shared picker. */
public final class ToolMaterialPolicy {
    private ToolMaterialPolicy() { }

    public static boolean hasExplicitBlockPicker(String tool) {
        return "single_brush".equals(tool);
    }

    public static boolean hasOwnGradientPalette(String tool) {
        return "gradient_brush".equals(tool);
    }

    public static boolean isNatureTool(String tool) {
        return tool != null && tool.startsWith("nature_");
    }

    /** Hidden legacy per-tool output masks cannot affect automatic tools. */
    public static String defaultAutomaticMask(String tool) {
        return PaintMask.SAME;
    }

    public static String normalizedMode(String mode, int selectedCount) {
        return PaintMask.CUSTOM.equals(mode) && selectedCount == 0 ? PaintMask.ALL : mode;
    }

    public static boolean allows(String tool, String mask, Set<String> selected,
                                 String sourceId, String replacementId) {
        // Explicit block, user-defined gradient stages, and nature profiles have
        // already chosen their destinations; never override those choices with
        // an unrelated legacy target mask.
        if (hasExplicitBlockPicker(tool) || hasOwnGradientPalette(tool) || isNatureTool(tool)) return true;
        if (PaintMask.CUSTOM.equals(mask)) return selected.contains(replacementId);
        return MaskRules.target(mask, sourceId, replacementId);
    }
}
