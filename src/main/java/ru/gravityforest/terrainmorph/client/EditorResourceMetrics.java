package ru.gravityforest.terrainmorph.client;

import java.util.Locale;

/** Render-thread accounting; these are allocation estimates, not driver VRAM measurements. */
public final class EditorResourceMetrics {
    private static long createdTargets;
    private static long destroyedTargets;
    private static int liveWidth;
    private static int liveHeight;
    private static int liveAuxiliaryFbos;
    private static long lastDisplayNanos;
    private static String display = "Memory: collecting...";

    private EditorResourceMetrics() { }

    public static void targetCreated(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Invalid target size");
        if (liveWidth != 0) throw new IllegalStateException("Old GPU target was not released");
        createdTargets++;
        liveWidth = width;
        liveHeight = height;
    }

    public static void targetDeleted() {
        if (liveWidth == 0) return;
        destroyedTargets++;
        liveWidth = 0;
        liveHeight = 0;
    }

    public static void auxiliaryFboCreated() { liveAuxiliaryFbos++; }
    public static void auxiliaryFboDeleted() { liveAuxiliaryFbos = Math.max(0, liveAuxiliaryFbos - 1); }

    public static long approximateTargetBytes() {
        // RGBA8 colour (4 bytes) + depth attachment (approximately 4 bytes) per pixel.
        return (long) liveWidth * liveHeight * 8L;
    }

    public static long liveTargets() { return createdTargets - destroyedTargets; }
    public static int auxiliaryFboCount() { return liveAuxiliaryFbos; }

    public static String display() {
        long now = System.nanoTime();
        if (now - lastDisplayNanos < 1_000_000_000L) return display;
        Runtime runtime = Runtime.getRuntime();
        long heapUsedMiB = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
        long heapCommittedMiB = runtime.totalMemory() / (1024 * 1024);
        double gpuMiB = approximateTargetBytes() / (1024.0 * 1024.0);
        display = String.format(Locale.ROOT,
                "Java %d/%d MiB | 3D буфер ~%.1f MiB | FB %d, GL FBO %d",
                heapUsedMiB, heapCommittedMiB, gpuMiB, liveTargets(), liveAuxiliaryFbos);
        lastDisplayNanos = now;
        return display;
    }
}
