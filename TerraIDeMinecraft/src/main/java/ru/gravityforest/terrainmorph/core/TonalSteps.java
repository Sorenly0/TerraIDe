package ru.gravityforest.terrainmorph.core;


public final class TonalSteps {
    private TonalSteps() { }
    public static int next(int rgb, int[] palette, boolean darken) {
        return new PreparedColorSteps(palette).tonal(rgb,darken);
    }
    
    public static double medianLightness(int[] colors) {
        double[] lightness = java.util.Arrays.stream(colors).filter(c -> c >= 0)
                .mapToDouble(c -> ColorScience.toLab(c).l()).sorted().toArray();
        if (lightness.length == 0) return Double.NaN;
        int m=lightness.length/2;
        return lightness.length%2==0 ? (lightness[m-1]+lightness[m])/2 : lightness[m];
    }
}
