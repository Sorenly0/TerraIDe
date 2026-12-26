package ru.gravityforest.terrainmorph.client;

import java.util.Locale;

/** Low-overhead, opt-in CPU diagnostics; no GPU timing claims. */
public final class EditorRenderMetrics {
    private static boolean enabled;
    private static long worldStart;
    private static long guiStart;
    private static long worldSum;
    private static long guiSum;
    private static long copySum;
    private static long brushSum, brushPeak, samplePeak;
    private static int brushFrames;
    private static String brushDisplay = "";
    private static int worldFrames;
    private static int guiFrames;
    private static int copyFrames;
    private static long lastUpdate;
    private static String display = "CPU: сбор замеров...";

    private EditorRenderMetrics() { }

    public static boolean isEnabled() { return enabled; }
    public static String display() { return display; }
    public static String brushDisplay() { return brushDisplay; }

    public static void recordBrush(long nanos) {
        brushFrames++;
        brushSum+=nanos;
        brushPeak=Math.max(brushPeak,nanos);
    }

    public static void recordSample(long nanos) {
        samplePeak=Math.max(samplePeak,nanos);
    }

    public static void toggle() {
        enabled = !enabled;
        reset();
    }

    public static void disable() {
        enabled = false;
        reset();
    }

    private static void reset() {
        worldStart = guiStart = worldSum = guiSum = copySum = 0L;
        brushSum=brushPeak=samplePeak=0L;
        brushFrames=0;
        brushDisplay="";
        worldFrames = guiFrames = copyFrames = 0;
        lastUpdate = System.nanoTime();
        display = "CPU: сбор замеров...";
    }

    public static void beginWorld() {
        if (enabled) worldStart = System.nanoTime();
    }

    public static void endWorld() {
        if (!enabled || worldStart == 0L) return;
        worldSum += Math.max(0L, System.nanoTime() - worldStart);
        worldFrames++;
        worldStart = 0L;
    }

    public static void beginGui() {
        if (enabled) guiStart = System.nanoTime();
    }

    public static void endGui() {
        if (!enabled || guiStart == 0L) return;
        guiSum += Math.max(0L, System.nanoTime() - guiStart);
        guiFrames++;
        guiStart = 0L;
        long now = System.nanoTime();
        if (now - lastUpdate < 1_000_000_000L) return;
        // Values are wall-clock CPU submission times, NOT GPU elapsed times.
        display = String.format(Locale.ROOT, "CPU мир %.2f мс | GUI %.2f мс | blit %.2f мс",
                millis(worldSum, worldFrames), millis(guiSum, guiFrames), millis(copySum, copyFrames));
        brushDisplay = String.format(Locale.ROOT,
                "CPU кисти %.2f мс/кадр, пик %.2f мс | расчёт цвета до %.2f мс",
                millis(brushSum,brushFrames),brushPeak/1e6,samplePeak/1e6);
        brushSum=brushPeak=samplePeak=0L;
        brushFrames=0;
        worldSum = guiSum = copySum = 0L;
        worldFrames = guiFrames = copyFrames = 0;
        lastUpdate = now;
    }

    public static void recordCopy(long nanos) {
        if (enabled) {
            copySum += Math.max(0L, nanos);
            copyFrames++;
        }
    }

    private static double millis(long nanos, int samples) {
        return samples > 0 ? nanos / (samples * 1_000_000.0) : 0.0;
    }
}
