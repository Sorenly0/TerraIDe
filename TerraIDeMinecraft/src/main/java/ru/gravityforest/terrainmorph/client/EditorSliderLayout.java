package ru.gravityforest.terrainmorph.client;

/** Shared coordinates for painted slider tracks and mouse hit testing.
 * All values use integer GUI pixels so 1:1 font glyphs never touch a track. */
public final class EditorSliderLayout {
    public static final int ROW_HEIGHT=18;
    public static final int BAR_OFFSET=12;
    public static final int BAR_HEIGHT=3;
    private EditorSliderLayout() { }

    public static boolean hits(int rowY,double mouseY) {
        int barY=rowY+BAR_OFFSET;
        return mouseY>=barY-4 && mouseY<=barY+5;
    }
}
