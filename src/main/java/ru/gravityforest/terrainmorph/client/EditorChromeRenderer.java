package ru.gravityforest.terrainmorph.client;

import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.util.Identifier;
import ru.gravityforest.terrainmorph.client.ToolCatalog.Tool;
import ru.gravityforest.terrainmorph.core.PaintMask;

public final class EditorChromeRenderer {
    public record CompactLabel(ButtonWidget widget, String label, boolean warning) { }
    public record ToolGlyph(ButtonWidget widget, String toolId, Identifier texture) { }
    public record TabGlyph(ButtonWidget widget, Identifier texture, String mode) { }

    public record Theme(int panel, int gold, int parchment, int shadow,
                        int white, int accent, int border) { }

    private EditorChromeRenderer() { }

    public static void drawCompactLabels(DrawContext context, TextRenderer font, List<CompactLabel> labels,
                                         int screenWidth, int screenHeight, int rightX, int rightWidth, Theme theme) {
        for (CompactLabel item : labels) {
            ButtonWidget widget = item.widget();
            if (!widget.visible) continue;
            int x = widget.getX(), y = widget.getY(), w = widget.getWidth(), h = widget.getHeight();
            if (y + h > screenHeight || x + w > screenWidth) continue;
            boolean rightButton = x >= rightX - 2 && x < rightX + rightWidth + 2;
            int fill = widget.isHovered() ? EditorPalette.HOVER
                    : rightButton ? EditorPalette.PANEL_ALT : theme.panel();
            context.fill(x, y, x + w, y + h, EditorPalette.BORDER);
            context.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
            String label = item.label();
            int color = item.warning() ? EditorPalette.WARNING : theme.white();
            int maxTextWidth = Math.max(4, w - 10);
            EditorTextFit.Lines lines = EditorTextFit.buttonLines(label, maxTextWidth, h,
                    text -> font.getWidth(EditorFont.body(text)));
            int textY = y + (h - (lines.second() == null ? 9 : 18)) / 2;
            drawFittedButtonLine(context, font, lines.first(), x, w, textY, maxTextWidth, color);
            if (lines.second() != null)
                drawFittedButtonLine(context, font, lines.second(), x, w, textY + 9, maxTextWidth, color);
        }
    }

    /** Full caption inside the button, without an ellipsis or reduced glyph height. */
    private static void drawFittedButtonLine(DrawContext context, TextRenderer font, String label,
                                             int buttonX, int buttonWidth, int y, int maxTextWidth, int color) {
        net.minecraft.text.Text rendered = EditorFont.body(label);
        int naturalWidth = font.getWidth(rendered);
        float scaleX = Math.min(1.0f, maxTextWidth / (float) Math.max(1, naturalWidth));
        float fittedWidth = naturalWidth * scaleX;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(buttonX + (buttonWidth - fittedWidth) / 2.0f, y);
        context.getMatrices().scale(scaleX, 1.0f);
        context.drawText(font, rendered, 0, 0, color, false);
        context.getMatrices().popMatrix();
    }

    public static void drawTabGlyphs(DrawContext context, List<TabGlyph> tabs, String selectedMode,
                                     Theme theme) {
        for (TabGlyph tab : tabs) {
            ButtonWidget widget = tab.widget();
            int x = widget.getX(), y = widget.getY(), w = widget.getWidth(), h = widget.getHeight();
            boolean active = selectedMode.equals(tab.mode());
            int fill = active ? EditorPalette.ACTIVE : widget.isHovered() ? EditorPalette.HOVER : theme.panel();
            context.fill(x, y, x + w, y + h, EditorPalette.BORDER);
            context.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
            int iconSize = Math.min(16, Math.min(w, h) - 8);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, tab.texture(),
                    x + (w - iconSize) / 2, y + (h - iconSize) / 2,
                    0, 0, iconSize, iconSize, 64, 64, 64, 64);
            if (active) context.fill(x + 4, y + h - 2, x + w - 4, y + h - 1, theme.accent());
            context.fill(x + 1, y + 1, x + w - 1, y + 2, EditorPalette.BORDER);
        }
    }

    public static void drawToolGlyphs(DrawContext context, List<ToolGlyph> glyphs, String selectedTool,
                                      String sourceMask, String targetMask, Theme theme) {
        for (ToolGlyph item : glyphs) {
            ButtonWidget widget = item.widget();
            if (!widget.visible) continue;
            int x = widget.getX(), y = widget.getY(), w = widget.getWidth(), h = widget.getHeight();
            boolean active = item.toolId().equals(selectedTool);
            boolean maskActive = item.toolId().equals("mask_source") ? PaintMask.CUSTOM.equals(sourceMask)
                    : item.toolId().equals("mask_target") && PaintMask.CUSTOM.equals(targetMask);
            int fill = active ? EditorPalette.ACTIVE : widget.isHovered() ? EditorPalette.HOVER : theme.panel();
            context.fill(x, y, x + w, y + h, EditorPalette.BORDER);
            context.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
            if (active) context.fill(x + 1, y + 1, x + 3, y + h - 1, theme.accent());
            int pad = w <= 18 ? 2 : 4;
            context.drawTexture(RenderPipelines.GUI_TEXTURED, item.texture(), x + pad, y + pad,
                    0.0f, 0.0f, w - pad * 2, h - pad * 2, 64, 64, 64, 64);
            if (maskActive && !active) context.fill(x + 4, y + h - 2, x + w - 4, y + h - 1, theme.accent());
            context.fill(x + 1, y + 1, x + w - 1, y + 2, EditorPalette.BORDER);
        }
    }

    public static void drawVerticalTools(DrawContext context, TextRenderer font, Tool[][] groups,
                                         String[] titles, int listX, int listWidth, int screenHeight,
                                         int scroll, int headerHeight, int columns, int iconStep, Theme theme) {
        int y = 36 - scroll;
        for (int group = 0; group < groups.length; group++) {
            if (y >= 29 && y < screenHeight - 67) {
                String heading = titles[group];
                int maxWidth = listWidth - 8;
                // Keep every category name visible without changing the icon grid.
                net.minecraft.text.Text caption = EditorFont.body(heading);
                int captionWidth = font.getWidth(caption);
                float fit = Math.min(1.0f, maxWidth / (float) Math.max(1, captionWidth));
                context.getMatrices().pushMatrix();
                context.getMatrices().translate(listX+3,y+2);
                context.getMatrices().scale(fit,1.0f);
                context.drawText(font,caption,0,0,theme.accent(),false);
                context.getMatrices().popMatrix();
                context.fill(listX + 2, y + 14, listX + listWidth - 18, y + 15, EditorPalette.BORDER);
            }
            y += headerHeight + ((groups[group].length + columns - 1) / columns) * iconStep + 7;
        }
    }
}
