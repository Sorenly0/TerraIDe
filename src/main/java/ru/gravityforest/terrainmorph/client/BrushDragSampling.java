package ru.gravityforest.terrainmorph.client;

/**
 * Client-side sampling schedule for fast brush drags. The actual world hit is
 * raycast at every intermediate screen position, so empty space terminates a
 * trail rather than causing a diagonal paint bridge between distant cliffs.
 */
final class BrushDragSampling {
    private BrushDragSampling() { }
    static final long MIN_EVENT_NS=12_000_000L;
    static final int PIXELS_PER_STEP=16;
    static final int MAX_STEPS=64;

    static boolean shouldSample(long previous,long current) {
        return previous==0 || current<previous || current-previous>=MIN_EVENT_NS;
    }

    static int steps(double fromX,double fromY,double toX,double toY) {
        if(!Double.isFinite(fromX)||!Double.isFinite(fromY)
                || !Double.isFinite(toX)||!Double.isFinite(toY))return 1;
        double distance=Math.hypot(toX-fromX,toY-fromY);
        return (int)Math.min(MAX_STEPS,Math.max(1,Math.ceil(distance/PIXELS_PER_STEP)));
    }
}
