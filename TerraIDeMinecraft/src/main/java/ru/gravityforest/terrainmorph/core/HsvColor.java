package ru.gravityforest.terrainmorph.core;


public final class HsvColor {
    private HsvColor() { }
    public static int rgb(int hue,int saturation,int value) {
        float h=Math.floorMod(hue,360)/360f;
        float s=Math.clamp(saturation,0,100)/100f;
        float v=Math.clamp(value,0,100)/100f;
        return java.awt.Color.HSBtoRGB(h,s,v)&0xFFFFFF;
    }
    public static int[] hsv(int rgb) {
        float[] hsv=java.awt.Color.RGBtoHSB((rgb>>16)&255,(rgb>>8)&255,rgb&255,null);
        return new int[]{Math.floorMod(Math.round(hsv[0]*360),360), Math.round(hsv[1]*100), Math.round(hsv[2]*100)};
    }
    public static int channel(int rgb,int channel,int value) {
        int v=Math.clamp(value,0,255);
        return switch(channel) {
            case 0 -> (rgb & 0x00FFFF) | (v << 16);
            case 1 -> (rgb & 0xFF00FF) | (v << 8);
            case 2 -> (rgb & 0xFFFF00) | v;
            default -> throw new IllegalArgumentException("channel");
        };
    }
}
