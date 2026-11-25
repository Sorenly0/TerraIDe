package ru.gravityforest.terrainmorph.core;


public final class TonalSteps {
    private TonalSteps() { }
    public static int next(int rgb, int[] palette, boolean darken) {
        if (palette.length == 0) return -1;
        ColorScience.Lab current = ColorScience.toLab(rgb);
        double bestScore = Double.POSITIVE_INFINITY;
        
        final double maxStep = 0.105;
        final double idealStep = 0.038;
        int best = -1;
        for (int i = 0; i < palette.length; i++) {
            ColorScience.Lab candidate = ColorScience.toLab(palette[i]);
            double diff = candidate.l() - current.l();
            if (darken ? diff >= -0.012 : diff <= 0.012) continue;
            if (Math.abs(diff) > maxStep) continue;
            
            double chromaDifference = Math.hypot(candidate.a()-current.a(),candidate.b()-current.b());
            double score = Math.abs(Math.abs(diff) - idealStep) + 0.72 * chromaDifference;
            if (score < bestScore) { bestScore = score; best = i; }
        }
        return best;
    }
    
    public static double medianLightness(int[] colors) {
        double[] lightness = java.util.Arrays.stream(colors).filter(c -> c >= 0)
                .mapToDouble(c -> ColorScience.toLab(c).l()).sorted().toArray();
        if (lightness.length == 0) return Double.NaN;
        int m=lightness.length/2;
        return lightness.length%2==0 ? (lightness[m-1]+lightness[m])/2 : lightness[m];
    }
}
