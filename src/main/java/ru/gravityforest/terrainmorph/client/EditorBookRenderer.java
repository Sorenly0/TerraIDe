package ru.gravityforest.terrainmorph.client;

import net.minecraft.client.gui.DrawContext;

/** Flat, editor-like panels with a restrained border and no ornamental header. */
public final class EditorBookRenderer {
    private EditorBookRenderer() { }

    public static void frame(DrawContext context, int x, int y, int w, int h, boolean secondary) {
        if (w < 16 || h < 16) return;
        int base = secondary ? EditorPalette.PANEL_ALT : EditorPalette.PANEL;
        context.fill(x, y, x + w, y + h, EditorPalette.SHADOW);
        context.fill(x + 1, y + 1, x + w - 1, y + h - 1, EditorPalette.BORDER);
        context.fill(x + 2, y + 2, x + w - 2, y + h - 2, base);
    }
}
