package ru.gravityforest.terrainmorph.client;

import ru.gravityforest.terrainmorph.core.ToolMaterialPolicy;
import ru.gravityforest.terrainmorph.core.BrushFootprint;

/** Compact vertical layout that follows the controls actually used by a tool. */
public final class EditorToolLayout {
    private EditorToolLayout() { }

    public static final int NATURE_MATERIAL_ROW_Y = 41;
    public static final int NATURE_LOOK_ROW_Y = 64;

    public static int commonSliderCount(String tool, String category, String shape) {
        // These counts must match ToolSliderCatalog.activeSliders(), or the
        // instrument heading cuts across the last global slider.
        int common = "biome_brush".equals(tool) ? 2
                : "Природа".equals(category) ? 3
                : ToolSliderCatalog.isDiscreteTool(tool) ? 2 : 3;
        return common + (BrushFootprint.needsSecondRadius(shape) ? 1 : 0);
    }

    public static int shapeY(String tool, boolean biome, boolean natureHeader) {
        if (biome) return 52;
        if (ToolMaterialPolicy.hasExplicitBlockPicker(tool)) return 79;
        if (natureHeader) return 87; // Material/rock choice + painting-pattern choice.
        return 41;
    }

    public static int parametersY(String tool, boolean biome, boolean natureHeader) {
        if (biome) return 119; // The biome selector finishes at Y=103.
        return shapeY(tool, false, natureHeader) + 35;
    }
}
