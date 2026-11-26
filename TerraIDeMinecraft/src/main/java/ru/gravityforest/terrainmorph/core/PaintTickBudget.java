package ru.gravityforest.terrainmorph.core;

/** Tick-aware CPU budget for editor painting. Never changes world state itself. */
public final class PaintTickBudget {
    // Keep several milliseconds free for post-tick housekeeping and other mods.
    public static final long MAX_TICK_NS = 46_000_000L;
    public static final long FAST_PAINT_NS = 43_000_000L;
    public static final long FILTER_PAINT_NS = 40_000_000L;
    public static final long IMMEDIATE_PAINT_NS = 2_000_000L;

    // A continuously overloaded vanilla tick used to starve queued jobs
    // forever. A very small, infrequent rescue slice guarantees an attempt
    // at progress without enabling an unbounded synchronous paint operation.
    public static final int STARVATION_TICKS = 8;
    public static final long RESCUE_PAINT_NS = 1_000_000L;

    // Give editing a bounded slice even when vanilla rendering/ticking has
    // consumed the nominal 46 ms ceiling. This is an explicit latency/throughput
    // tradeoff, not a claim that a loaded server will retain 20 TPS.
    public static final int RESERVED_PAINT_MS = Math.clamp(
            Integer.getInteger("terraide.paint.reserveMs",4),0,12);
    private PaintTickBudget() { }
    public static long paintDeadline(long tickStartNs,long nowNs,boolean directBrush) {
        return withReserve(deadline(tickStartNs,nowNs,directBrush),nowNs,RESERVED_PAINT_MS);
    }
    public static long withReserve(long normalDeadline,long nowNs,int reserveMs) {
        return Math.max(normalDeadline,nowNs+Math.clamp(reserveMs,0,12)*1_000_000L);
    }

    public static boolean needsRescue(int consecutiveStarvedTicks) {
        return consecutiveStarvedTicks >= STARVATION_TICKS;
    }

    public static long deadline(long tickStartNs, long nowNs, boolean directBrush) {
        long remaining = Math.max(0L, MAX_TICK_NS - Math.max(0L, nowNs - tickStartNs));
        return nowNs + Math.min(remaining, directBrush ? FAST_PAINT_NS : FILTER_PAINT_NS);
    }

    /**
     * Divide a remaining shared tick budget between multiple players. Each
     * remaining job receives at least an equal share, so a very expensive
     * first stroke cannot starve later jobs. One job retains the full budget.
     */
    public static long fairJobDeadline(long nowNs, long sharedDeadlineNs, int jobsRemaining) {
        if (jobsRemaining <= 0) throw new IllegalArgumentException("jobsRemaining");
        if (sharedDeadlineNs <= nowNs) return nowNs;
        return nowNs + (sharedDeadlineNs - nowNs) / jobsRemaining;
    }

    /** Bound immediate network-callback painting by the current tick too. */
    public static long immediateDeadline(long tickStartNs, long nowNs) {
        long byImmediate = nowNs + IMMEDIATE_PAINT_NS;
        if (tickStartNs == 0L) return byImmediate;
        long remaining = Math.max(0L, MAX_TICK_NS - Math.max(0L, nowNs - tickStartNs));
        return nowNs + Math.min(IMMEDIATE_PAINT_NS, remaining);
    }

    public static boolean hasBudget(long deadlineNs, long nowNs) {
        return deadlineNs > nowNs;
    }
}
