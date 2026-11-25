package ru.gravityforest.terrainmorph.core;


public final class ChromaSteps {
    private ChromaSteps() { }
    public static int next(int current, int[] palette, boolean increase) {
        ColorScience.Lab start = ColorScience.toLab(current);
        double initial = start.chroma();
        double best = Double.POSITIVE_INFINITY;
        int chosen = -1;
        for (int index = 0; index < palette.length; index++) {
            ColorScience.Lab candidate = ColorScience.toLab(palette[index]);
            double step = (candidate.chroma() - initial) * (increase ? 1 : -1);
            if (step < 0.006) continue; 
            double lightness = Math.abs(candidate.l() - start.l());
            if (lightness > 0.20) continue;
            double huePenalty = 0;
            if (initial > 0.015 && candidate.chroma() > 0.015) {
                double delta = Math.atan2(Math.sin(candidate.hue()-start.hue()), Math.cos(candidate.hue()-start.hue()));
                if (Math.abs(delta) > Math.toRadians(40)) continue;
                huePenalty = Math.abs(delta) / Math.PI;
            }
            double score = step + lightness * 0.20 + huePenalty * 0.12;
            if (score < best) { best = score; chosen = index; }
        }
        return chosen;
    }
}
