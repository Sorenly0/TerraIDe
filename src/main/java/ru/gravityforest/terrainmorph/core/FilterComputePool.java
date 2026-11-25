package ru.gravityforest.terrainmorph.core;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pure CPU computation only. Tasks read a frozen primitive grid and write
 * disjoint rows. No world, registry, chunk, mutable cursor or server reference
 * may be captured. The call returns only after every worker has completed.
 *
 * A bounded pool avoids competing with Minecraft's own common pool. Leave
 * at least two logical processors available by default. Set
 * -Dterraide.compute.workers=1 to disable parallel filtering.
 */
public final class FilterComputePool {
    @FunctionalInterface
    public interface Rows { void compute(int fromInclusive, int toExclusive); }
    private static final int CPU = Runtime.getRuntime().availableProcessors();
    private static final int WORKERS = Math.clamp(
            Integer.getInteger("terraide.compute.workers", Math.max(1, Math.min(4, CPU-2))), 1, 8);
    private static final long MIN_WORK = 48000L;
    private static final AtomicInteger THREAD_IDS=new AtomicInteger();
    private static final ForkJoinPool POOL = WORKERS == 1 ? null : new ForkJoinPool(WORKERS,
            p -> {
                ForkJoinWorkerThread worker=ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(p);
                worker.setName("TerraIDE-filter-"+THREAD_IDS.incrementAndGet());
                worker.setDaemon(true);
                return worker;
            }, null, false);
    private FilterComputePool() { }
    public static int workers() { return WORKERS; }

    public static void rows(int height,long workPerRow,boolean parallel,Rows computation) {
        if(height<0 || workPerRow<0) throw new IllegalArgumentException("Invalid filter dimensions");
        if(height==0)return;
        if(!parallel || POOL==null || height<8 || workPerRow< (MIN_WORK+height-1)/height) {
            computation.compute(0,height);
            return;
        }
        // The calling server thread computes its own stripe instead of
        // blocking on an entirely external task. All borrowed input remains
        // valid until the submitted stripes have joined, including failures.
        int parts=Math.min(WORKERS,height);
        int split=height/parts;
        Stripe remainder=new Stripe(split,height,parts-1,computation);
        POOL.execute(remainder);
        try { computation.compute(0,split); }
        finally { remainder.join(); }
    }
    private static final class Stripe extends RecursiveAction {
        private final int start,end,parts;
        private final Rows rows;
        Stripe(int start,int end,int parts,Rows rows) {
            this.start=start;this.end=end;this.parts=parts;this.rows=rows;
        }
        @Override protected void compute() {
            if(parts<=1) { rows.compute(start,end);return; }
            int leftParts=parts/2;
            int mid=start+(int)((long)(end-start)*leftParts/parts);
            Stripe left=new Stripe(start,mid,leftParts,rows);
            left.fork();
            // Even on failure join the fork before returning to the owner
            // of the borrowed input grid, preventing use-after-reuse.
            try {new Stripe(mid,end,parts-leftParts,rows).compute();}
            finally {left.join();}
        }
    }
}
