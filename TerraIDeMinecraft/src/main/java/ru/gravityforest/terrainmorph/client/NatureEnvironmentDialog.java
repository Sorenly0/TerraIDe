package ru.gravityforest.terrainmorph.client;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import ru.gravityforest.terrainmorph.core.GeologyProfile;
import ru.gravityforest.terrainmorph.core.NatureEnvironment;

public final class NatureEnvironmentDialog {
    public enum Action { NONE, CLOSE, ENVIRONMENT, GEOLOGY }
    public record Selection(Action action, String environment) { }
    public record Bounds(int x, int y, int width, int height) { }

    private NatureEnvironmentDialog() { }

    public static Bounds bounds(int screenWidth, int screenHeight) {
        int width = Math.min(390, screenWidth - 28);
        int height = Math.min(285, screenHeight - 28);
        return new Bounds((screenWidth - width) / 2, (screenHeight - height) / 2, width, height);
    }

    public static Selection select(int screenWidth, int screenHeight, double mouseX, double mouseY) {
        Bounds bounds = bounds(screenWidth, screenHeight);
        int x = bounds.x(), y = bounds.y(), w = bounds.width(), h = bounds.height();
        if (mouseX < x || mouseX > x + w || mouseY < y || mouseY > y + h
                || (mouseX > x + w - 36 && mouseY < y + 34))
            return new Selection(Action.CLOSE, null);
        if (mouseY >= y + h - 40 && mouseY < y + h - 22
                && mouseX >= x + 10 && mouseX <= x + w - 10)
            return new Selection(Action.GEOLOGY, null);
        int rowHeight = Math.max(22, Math.min(31, (h - 91) / 6));
        int half = (w - 30) / 2;
        for (int i = 0; i < NatureEnvironment.MODES.length; i++) {
            int bx = x + 10 + (i % 2) * (half + 9);
            int by = y + 52 + (i / 2) * rowHeight;
            if (mouseX >= bx && mouseX < bx + half && mouseY >= by && mouseY < by + rowHeight - 3)
                return new Selection(Action.ENVIRONMENT, NatureEnvironment.MODES[i]);
        }
        return new Selection(Action.NONE, null);
    }

    public static void draw(DrawContext context, TextRenderer font, int screenWidth, int screenHeight,
                            String environment, String geology, int foreground, int accent, int muted) {
        Bounds bounds = bounds(screenWidth, screenHeight);
        int x = bounds.x(), y = bounds.y(), w = bounds.width(), h = bounds.height();
        context.fill(0, 0, screenWidth, screenHeight, 0x880A0E13);
        context.fill(x - 1, y - 1, x + w + 1, y + h + 1, EditorPalette.SHADOW);
        context.fill(x, y, x + w, y + h, EditorPalette.BORDER);
        context.fill(x + 1, y + 1, x + w - 1, y + h - 1, EditorPalette.PANEL);
        context.drawText(font, EditorFont.text("МАТЕРИАЛЫ МЕСТНОСТИ"), x + 12, y + 12, foreground, false);
        context.drawText(font, EditorFont.text("×"), x + w - 23, y + 12, accent, false);
        context.drawText(font, EditorFont.text("Авто — по биому. Вручную — набор блоков."), x + 11, y + 31, muted, false);
        int rowHeight = Math.max(22, Math.min(31, (h - 91) / 6));
        int half = (w - 30) / 2;
        for (int i = 0; i < NatureEnvironment.MODES.length; i++) {
            int bx = x + 10 + (i % 2) * (half + 9);
            int by = y + 52 + (i / 2) * rowHeight;
            boolean selected = NatureEnvironment.MODES[i].equals(environment);
            context.fill(bx, by, bx + half, by + rowHeight - 3, EditorPalette.BORDER);
            context.fill(bx + 1, by + 1, bx + half - 1, by + rowHeight - 4, selected ? EditorPalette.ACTIVE : EditorPalette.PANEL_ALT);
            String label = NatureEnvironment.LABELS[i];
            String title = (selected ? "✓ " : "") + label;
            float labelScale = Math.min(1.0f,(half - 12)/(float)Math.max(1,font.getWidth(EditorFont.text(title))));
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(bx+5,by+6);
            context.getMatrices().scale(labelScale,labelScale);
            context.drawText(font, EditorFont.text(title), 0, 0,
                    selected ? accent : foreground, false);
            context.getMatrices().popMatrix();
        }
        context.fill(x + 10, y + h - 40, x + w - 10, y + h - 23, EditorPalette.BORDER);
        context.fill(x + 11, y + h - 39, x + w - 11, y + h - 24, EditorPalette.PANEL_ALT);
        context.drawText(font, EditorFont.text("Порода: " + GeologyProfile.label(geology) + "  [изменить]"),
                x + 15, y + h - 36, accent, false);
        context.drawText(font, EditorFont.text("Не меняет биом, рисунок покрытия или рельеф."),
                x + 11, y + h - 17, muted, false);
    }
}
