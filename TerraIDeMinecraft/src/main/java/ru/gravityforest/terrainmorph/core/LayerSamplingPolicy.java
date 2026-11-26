package ru.gravityforest.terrainmorph.core;

/**
 * Maximum in-plane dependency distance of one output pixel. A layer with
 * already-painted cells may omit samples farther away from every NEW target.
 * Negative means that the tool's dependencies are not proven local.
 *
 * These values deliberately overestimate circular kernels (Chebyshev halo).
 * Two-stage opening/closing has a 2*r dependency, and blend scatter scans a
 * wider 2*r+1 neighborhood. Preview/gradients and nature use their own paths.
 */
public final class LayerSamplingPolicy {
    private LayerSamplingPolicy() { }

    public static int influenceRadius(String tool, RgbFilter.Operation fallback, int kernel) {
        return switch (tool) {
            case "harmony", "tone", "temperature", "tonal_dark", "tonal_light",
                    "saturation", "sat_more", "sat_less", "rgb_contrast",
                    "rgb_brighten", "rgb_darken" -> 0;
            case "tonal_open", "tonal_close" -> 2 * kernel;
            case "blend_scatter" -> 2 * kernel + 1;
            case "gradient", "rgb_gaussian", "rgb_mean", "rgb_median",
                    "material_median", "tonal_median", "tonal_erode", "tonal_dilate" -> kernel;
            case "none" -> switch (fallback) {
                case OPEN, CLOSE -> 2 * kernel;
                case ERODE, DILATE, MEDIAN, MEAN, GAUSSIAN -> kernel;
                case BRIGHTEN, DARKEN, CONTRAST, SATURATE, DESATURATE -> 0;
            };
            default -> -1;
        };
    }

    /** Harmony and tone can use the snapshot's central color as their anchor. */
    public static boolean needsCenter(String tool, int anchor) {
        return anchor < 0 && ("harmony".equals(tool) || "tone".equals(tool));
    }
}
