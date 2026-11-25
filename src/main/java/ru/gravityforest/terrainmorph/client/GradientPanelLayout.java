package ru.gravityforest.terrainmorph.client;

/** Small, self-contained scrolling math for the gradient palette dock. */
public final class GradientPanelLayout {
    private GradientPanelLayout() { }

    // One row has a readable title and separate controls above its percentage track.
    public static final int ROW_HEIGHT = 26;
    public static final int CONTROL_WIDTH = 14;
    public static final int CONTROL_HEIGHT = 14;
    public static final int CONTROL_OFFSET_Y = 1;
    public static final int BAR_OFFSET_Y = 21;
    public static final int PERCENT_OFFSET_Y = 16;

    public static int controlsX(int x, int width) {
        return x+width-3*(CONTROL_WIDTH+1)-2;
    }
    public static int barX(int toolX) { return toolX+25; }
    public static int barWidth(int toolWidth) { return Math.max(24,toolWidth-70); }
    public static boolean hitsWeightTrack(int rowY, double mouseY) {
        return mouseY>=rowY+BAR_OFFSET_Y-4 && mouseY<rowY+ROW_HEIGHT-1;
    }
    public static int visibleRows(int top, int bottom, int rowHeight) {
        if(rowHeight<=0 || bottom<=top)return 0;
        return Math.max(0,(bottom-top)/rowHeight);
    }
    public static int maxScroll(int entries, int rows) {
        return Math.max(0,entries-rows);
    }
    public static int indexAt(int top,int rowHeight,int scroll,int mouseY) {
        if(rowHeight<=0 || mouseY<top)return -1;
        return scroll+(mouseY-top)/rowHeight;
    }
}
