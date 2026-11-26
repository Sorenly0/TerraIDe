package ru.gravityforest.terrainmorph.core;

/** Exact tie-breaking of nearby Lab candidates with a cheap squared-distance prefilter. */
public final class ColorCandidateDistance {
    private static final double TOLERANCE = 1e-7;

    private ColorCandidateDistance() { }

    /** Never discard a candidate that can beat the incumbent or win a source-block tie. */
    public static boolean couldImprove(double squaredDistance, double bestDistance,
                                       boolean originalBlock) {
        if (Double.isInfinite(bestDistance)) return true;
        if (squaredDistance < bestDistance * bestDistance) return true;
        if (!originalBlock) return false;
        double limit = bestDistance + TOLERANCE;
        return squaredDistance < limit * limit;
    }

    /** Matches the previous floating-point tolerance and original-material tie breaker. */
    public static boolean better(double distance, double bestDistance, boolean originalBlock) {
        return distance < bestDistance - TOLERANCE
                || (originalBlock && Math.abs(distance - bestDistance) < TOLERANCE);
    }
}
