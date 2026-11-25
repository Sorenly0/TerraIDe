package ru.gravityforest.terrainmorph.core;

/**
 * Reverse-ordered cursor for non-blocking undo/redo. The engine processes
 * recorded edits from the last change to the first, just as synchronous
 * history did. Each index is consumed exactly once across server ticks.
 */
public final class HistoryBatchCursor {
    private final int total;
    private int next;

    public HistoryBatchCursor(int total) {
        if (total < 0) throw new IllegalArgumentException("total");
        this.total = total;
        this.next = total - 1;
    }

    public boolean hasNext() { return next >= 0; }
    public int peek() {
        if (!hasNext()) throw new IllegalStateException("History batch exhausted");
        return next;
    }
    public int take() { int result=peek();next--;return result; }
    public int total() { return total; }
    public int processed() { return total - next - 1; }
    public int remaining() { return next + 1; }
    public int remainingEndExclusive() { return next + 1; }
    public int percent() { return total == 0 ? 100 : (int) ((long) processed() * 100L / total); }
}
