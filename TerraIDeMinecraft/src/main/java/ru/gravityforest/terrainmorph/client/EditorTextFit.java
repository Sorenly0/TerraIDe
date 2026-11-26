package ru.gravityforest.terrainmorph.client;

import java.util.function.ToIntFunction;

/** Pixel-width-based label fitting, independent of Minecraft GUI scale. */
public final class EditorTextFit {
    private EditorTextFit() { }

    public record Lines(String first, String second) { }

    /** Prefer a single line; use a pair of complete lines only when it improves readability. */
    public static Lines buttonLines(String text, int width, int height, ToIntFunction<String> measure) {
        if (text == null || text.isEmpty()) return new Lines("", null);
        Lines single = new Lines(text, null);
        if (height < 19 || text.indexOf(' ') < 0) return single;
        double oneScale = ratio(width, measure.applyAsInt(text));
        if (oneScale >= 0.92) return single;
        Lines best = single;
        double bestScale = oneScale;
        for (int split = text.indexOf(' '); split >= 0; split = text.indexOf(' ', split + 1)) {
            String a = text.substring(0, split).strip();
            String b = text.substring(split + 1).strip();
            if (a.isEmpty() || b.isEmpty()) continue;
            double twoScale = ratio(width, Math.max(measure.applyAsInt(a), measure.applyAsInt(b)));
            if (twoScale > bestScale + 0.09) {
                bestScale = twoScale;
                best = new Lines(a, b);
            }
        }
        return best;
    }

    /** Share paired-button space according to real caption widths instead of 50/50. */
    public static int firstButtonWidth(int totalWidth, int gap, String first, String second,
                                       ToIntFunction<String> measure) {
        int free = Math.max(2, totalWidth - gap);
        int firstNeed = Math.max(1, measure.applyAsInt(first) + 10);
        int secondNeed = Math.max(1, measure.applyAsInt(second) + 10);
        int candidate = (int) Math.round(free * firstNeed / (double) (firstNeed + secondNeed));
        int min = Math.min(38, free / 2);
        return Math.max(min, Math.min(free - min, candidate));
    }

    private static double ratio(int width, int measured) {
        return Math.min(1.0, Math.max(1, width) / (double) Math.max(1, measured));
    }
}
