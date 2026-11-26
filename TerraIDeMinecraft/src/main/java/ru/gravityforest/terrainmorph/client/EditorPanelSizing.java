package ru.gravityforest.terrainmorph.client;

/** Responsive heights in logical Minecraft GUI pixels, independent of framebuffer scale. */
public final class EditorPanelSizing {
    private EditorPanelSizing() { }

    public static int historyHeight(int guiHeight, boolean gradient, boolean expanded) {
        if(guiHeight<=0)return 0;
        // The gradient needs room for multi-line palette rows. For tools
        // without a palette, turn the otherwise blank middle area into history.
        double ratio=expanded ? 0.37 : gradient ? 0.245 : 0.38;
        int wanted=(int)Math.round(guiHeight*ratio);
        int minimum=gradient?94:115;
        int maximum=expanded?220:gradient?148:238;
        return Math.min(Math.max(0,guiHeight-65),Math.clamp(wanted,minimum,maximum));
    }
}
