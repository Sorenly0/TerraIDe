package ru.gravityforest.terrainmorph.client;

import java.awt.image.BufferedImage;


public final class TextureColorMath {
    private TextureColorMath() { }
    public enum Statistic { MEAN, MEDIAN }

    public static final class Accumulator {
        private final long[][] histogram = new long[3][256];
        private final long[] sums = new long[3];
        private long total;

        public void add(BufferedImage image) {
            if (image == null) return;
            int h = image.getHeight();
            
            if (h > image.getWidth() && h % image.getWidth() == 0) h = image.getWidth();
            for (int y = 0; y < h; y++) for (int x = 0; x < image.getWidth(); x++) {
                int pixel = image.getRGB(x, y);
                int a = pixel >>> 24;
                if (a < 32) continue;
                int[] channels = { (pixel >>> 16) & 255, (pixel >>> 8) & 255, pixel & 255 };
                for (int c = 0; c < 3; c++) {
                    histogram[c][channels[c]] += a;
                    sums[c] += (long) channels[c] * a;
                }
                total += a;
            }
        }

        public int color(Statistic statistic) {
            if (total == 0) return -1;
            int[] rgb = new int[3];
            for (int channel = 0; channel < 3; channel++) {
                if (statistic == Statistic.MEAN) {
                    rgb[channel] = (int) Math.round(sums[channel] / (double) total);
                } else {
                    long sum = 0, threshold = (total + 1) / 2;
                    for (int i = 0; i < 256; i++) {
                        sum += histogram[channel][i];
                        if (sum >= threshold) { rgb[channel] = i; break; }
                    }
                }
            }
            return rgb[0] << 16 | rgb[1] << 8 | rgb[2];
        }
    }

    public static int compute(BufferedImage image, Statistic statistic) {
        Accumulator accumulator = new Accumulator();
        accumulator.add(image);
        return accumulator.color(statistic);
    }
}
