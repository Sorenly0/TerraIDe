package ru.gravityforest.terrainmorph.client;


public final class EditorLayout {
    private EditorLayout() { }
    public static int railWidth(int guiWidth) {
        return 3;
    }
    public static int toolListWidth(int guiWidth) {
        return 84; 
    }
    public static int toolWidth(int guiWidth) {
        return guiWidth < 640 ? Math.clamp((int)Math.round(guiWidth*0.19),112,145)
                : Math.clamp((int)Math.round(guiWidth*0.18),144,208);
    }
    public static int leftEdge(int guiWidth) { return railWidth(guiWidth) + toolListWidth(guiWidth) + toolWidth(guiWidth) + 13; }
    public static int panelWidth(int guiWidth) { return rightWidth(guiWidth); }
    public static int rightWidth(int guiWidth) {
        return guiWidth < 640 ? Math.clamp((int)Math.round(guiWidth*0.235),116,154)
                : Math.clamp((int)Math.round(guiWidth*0.19),150,236);
    }
    public static int rightX(int guiWidth) { return guiWidth - rightWidth(guiWidth) - 4; }
    public static int leftBottom(int guiHeight, boolean palette) {
        return Math.min(guiHeight - 8, palette ? 382 : 344);
    }
    public static int rightBottom(int guiHeight) { return Math.min(guiHeight - 8, 365); }
    public static boolean overWorld(double x, double y, int guiWidth, int guiHeight) {
        return EditorViewport.area(guiWidth,guiHeight).contains(x,y);
    }
    public static boolean overWorld(double x, int guiWidth) {
        return x >= leftEdge(guiWidth) + 4 && x < rightX(guiWidth) - 7;
    }
}
