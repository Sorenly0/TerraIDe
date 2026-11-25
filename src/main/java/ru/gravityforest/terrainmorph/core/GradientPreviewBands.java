package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;

/** Horizontal display columns for a weighted palette, preserving a visible sample of every active stop. */
public final class GradientPreviewBands {
    private GradientPreviewBands() { }

    public static int[] indices(List<Integer> weights, int columns) {
        if (weights.isEmpty() || columns <= 0) return new int[0];
        List<Integer> active = new ArrayList<>();
        long total = 0;
        for (int i = 0; i < weights.size(); i++) {
            int weight = Math.max(0, weights.get(i));
            if (weight > 0) {
                active.add(i);
                total += weight;
            }
        }
        if (active.isEmpty()) return new int[columns];
        if (columns < active.size()) throw new IllegalArgumentException("preview narrower than active palette");

        int[] widths = new int[weights.size()];
        double[] fractions = new double[weights.size()];
        int free = columns - active.size();
        int left = free;
        for (int i : active) {
            double proportional = free * (Math.max(0, weights.get(i)) / (double) total);
            int extra = (int) Math.floor(proportional);
            widths[i] = 1 + extra;
            left -= extra;
            fractions[i] = proportional - extra;
        }
        while (left-- > 0) {
            int best = active.get(0);
            for (int i : active) if (fractions[i] > fractions[best]) best = i;
            widths[best]++;
            fractions[best] = -1;
        }

        int[] result = new int[columns];
        int cursor = 0;
        for (int i : active) {
            for (int x = 0; x < widths[i]; x++) result[cursor++] = i;
        }
        return result;
    }
}
