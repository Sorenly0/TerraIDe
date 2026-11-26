package ru.gravityforest.terrainmorph.client;

/** Shared, coordinate-safe layout of the HSV controls and material recommendation grid. */
public final class HsvPanelLayout {
    public static final int PICKER_Y = 136;
    public static final int RGB_STEP = 21;
    public static final int TEXTURE_OFFSET = 67;
    public static final int TEXTURE_STEP = 23;
    public static final int MATCH_SECTION_GAP = 7;
    public static final int MATCH_HEADER_HEIGHT = 18;
    public static final int MATCH_CARD_GAP = 2;
    public static final int MATCH_ROW = 21;
    public static final int MATCH_GAP = 5;
    public static final int PANEL_PADDING = 10;
    public static final int PALETTE_GAP = 9;

    private HsvPanelLayout() { }

    public static int pickerSize(int panelWidth, int screenHeight) {
        // Reserve a real second column for the live material palette.
        // Keep enough vertical space for 8 recommended blocks in two columns.
        return Math.max(60, Math.min(136, Math.min(panelWidth - 96, screenHeight - 407)));
    }

    public static int paletteX(int pickerX, int pickerSize) {
        return pickerX + pickerSize + PALETTE_GAP;
    }

    public static int palettePatchY(int pickerY) {
        // Keep the preview swatch aligned with the top edge of the HSV square.
        return pickerY;
    }

    public static int palettePatchHeight(int pickerSize) {
        // Match the HSV square height so both blocks read as one row.
        return Math.max(18, pickerSize);
    }

    public static int paletteRibbonY(int pickerY,int pickerSize) {
        return pickerY + pickerSize + 8;
    }

    public static int paletteTitleY(int pickerY) {
        // Above both HSV and material preview, clear of the eyedropper button.
        return pickerY - 12;
    }

    public static int paletteWidth(int panelWidth, int pickerSize) {
        return Math.max(0, panelWidth - 2 * PANEL_PADDING - pickerSize - PALETTE_GAP);
    }

    public static int rgbY(int baseY, int index) {
        return baseY + index * RGB_STEP;
    }

    public static int textureY(int baseY, int index) {
        return baseY + TEXTURE_OFFSET + index * TEXTURE_STEP;
    }

    public static int matchesHeaderY(int rgbBaseY) {
        // Texture track ends at second slider Y + 17; start the block section
        // after a gap instead of a brittle offset from the RGB section.
        return textureY(rgbBaseY, 1) + 17 + MATCH_SECTION_GAP;
    }

    public static int matchesY(int rgbBaseY) {
        return matchesHeaderY(rgbBaseY) + MATCH_HEADER_HEIGHT + MATCH_CARD_GAP;
    }

    public static int columns(int screenHeight, int listTop, int panelWidth, int count) {
        // Prefer readable two-column cards. In short windows use a compact grid
        // instead of showing a single card with wheel-only pagination.
        int available = Math.max(0, screenHeight - listTop - 8);
        int normalRows = (count + 1) / 2;
        return available < normalRows * MATCH_ROW && panelWidth >= 175 ? 4 : 2;
    }

    public static int cellWidth(int panelWidth, int columns) {
        return Math.max(20, (panelWidth - 2 * PANEL_PADDING - (columns - 1) * MATCH_GAP) / columns);
    }

    public static int cellX(int panelX, int panelWidth, int columns, int index) {
        return panelX + PANEL_PADDING + index % columns * (cellWidth(panelWidth, columns) + MATCH_GAP);
    }

    public static int cellY(int listTop, int columns, int index) {
        return listTop + index / columns * MATCH_ROW;
    }

    public static int visibleMatches(int screenHeight, int listTop, int columns, int count) {
        int rows = Math.max(0, (screenHeight - 8 - listTop) / MATCH_ROW);
        return Math.max(0, Math.min(count, rows * columns));
    }

    public static int maximumScroll(int count, int visible) {
        return Math.max(0, count - visible);
    }
}
