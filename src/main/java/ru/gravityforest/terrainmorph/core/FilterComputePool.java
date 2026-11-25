package ru.gravityforest.terrainmorph.core;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Semaphore;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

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
    private static final long SPARSE_WORK = 12000L;
    private static final Semaphore ACTIVE_BATCH = new Semaphore(1);
    private static final AtomicInteger THREAD_IDS=new AtomicInteger();
    private static final ForkJoinPool POOL = WORKERS == 1 ? null : new ForkJoinPool(WORKERS-1,
            p -> {
                ForkJoinWorkerThread worker=ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(p);
                worker.setName("TerraIDE-filter-"+THREAD_IDS.incrementAndGet());
                worker.setDaemon(true);
                return worker;
            }, null, false);
    private FilterComputePool() { }
    public static int workers() { return WORKERS; }

    /**
     * Non-blocking admission: at most one background computation or synchronous
     * parallel batch owns the pool. A rejected caller may use its normal
     * synchronous path. Cancellation never releases the permit before the
     * running task exits. Suppliers must contain only owned, pure data.
     */
    public static <T> CompletableFuture<T> trySubmit(Supplier<T> computation) {
        if(POOL==null || !ACTIVE_BATCH.tryAcquire())return null;
        CompletableFuture<T> result=new CompletableFuture<>();
        try {
            POOL.execute(()->{
                try {
                    if(!result.isCancelled())result.complete(computation.get());
                } catch(Throwable failure) {
                    result.completeExceptionally(failure);
                } finally { ACTIVE_BATCH.release(); }
            });
        } catch(RuntimeException|Error failure) {
            ACTIVE_BATCH.release();
            throw failure;
        }
        return result;
    }

    public static void rows(int height,long workPerRow,boolean parallel,Rows computation) {
        if(height<0 || workPerRow<0) throw new IllegalArgumentException("Invalid filter dimensions");
        if(height==0)return;
        if(!parallel || !tryRanges(height,workPerRow,MIN_WORK,8,computation))computation.compute(0,height);
    }

    /** Indexed output ranges; caller must guarantee disjoint destination cells. */
    public static boolean trySelected(int count,long workPerItem,int[] offsets,Rows computation) {
        if(count<64 || workPerItem<(SPARSE_WORK+count-1)/count || POOL==null)return false;
        // Public indexed APIs may be called with duplicates or unsorted input.
        // Preserve their sequential semantics rather than introduce a data race.
        if(offsets!=null)for(int i=1;i<count;i++)if(offsets[i]<=offsets[i-1])return false;
        return tryRanges(count,workPerItem,SPARSE_WORK,64,computation);
    }

    private static boolean tryRanges(int count,long work,long threshold,int minItems,Rows computation) {
        if(POOL==null || count<minItems || work<(threshold+count-1)/count || !ACTIVE_BATCH.tryAcquire())return false;
        try {
            // Only one shared parallel batch at a time, including nested or
            // concurrent callers. They fall back instead of oversubscribing.
            int parts=Math.min(WORKERS,Math.max(2,count/minItems+1));
            int split=count/parts;
            Stripe remainder=new Stripe(split,count,parts-1,computation);
            POOL.execute(remainder);
            try { computation.compute(0,split); }
            finally { remainder.join(); }
            return true;
        } finally { ACTIVE_BATCH.release(); }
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
