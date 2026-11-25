package ru.gravityforest.terrainmorph.client;

/** Fixed logical-GUI positions shared by the masks page and its hit-testing. */
public final class MaskPageLayout {
    private MaskPageLayout() { }

    public static final int MODE_BUTTON_Y = 106;
    public static final int MODE_BUTTON_HEIGHT = 27;
    public static final int HEIGHT_BUTTON_Y = 145;
    public static final int HEIGHT_BUTTON_HEIGHT = 24;
    public static final int LOWER_LABEL_Y = 177;
    public static final int LOWER_SLIDER_Y = 201;
    public static final int LOWER_SLIDER_HIT_TOP = 193;
    public static final int LOWER_SLIDER_HIT_BOTTOM = 213;
    public static final int UPPER_LABEL_Y = 227;
    public static final int UPPER_SLIDER_Y = 251;
    public static final int UPPER_SLIDER_HIT_TOP = 243;
    public static final int UPPER_SLIDER_HIT_BOTTOM = 263;

    public static int selectedListTop(boolean heightEnabled) { return heightEnabled ? 279 : 189; }
    public static int selectedListVisibleRows(int listTop, int listBottom) {
        int listHeight = Math.max(34, listBottom - listTop - 16);
        return Math.max(1, (listHeight - 8) / 19);
    }
}
