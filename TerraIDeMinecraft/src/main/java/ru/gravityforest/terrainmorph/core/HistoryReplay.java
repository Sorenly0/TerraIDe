package ru.gravityforest.terrainmorph.core;
/** Ordered replay and successful subset of an immutable journal. A missing
 * chunk or exception must not consume the next entry. */
public final class HistoryReplay<S> {
    private final CompactChangeLog<S> journal;
    private final HistoryBatchCursor cursor;
    private final CompactChangeLog.Builder<S> applied;
    private final boolean undo;
    private int skipped;
    public HistoryReplay(CompactChangeLog<S> journal,boolean undo){
        this.journal=java.util.Objects.requireNonNull(journal);this.undo=undo;
        cursor=new HistoryBatchCursor(journal.size());
        applied=new CompactChangeLog.Builder<>(Math.min(journal.size(),4096));
    }
    public boolean hasNext(){return cursor.hasNext();}
    public long coordinate(){return journal.coordinateAt(cursor.peek());}
    public S expected(){int i=cursor.peek();return undo?journal.afterAt(i):journal.beforeAt(i);}
    public S target(){int i=cursor.peek();return undo?journal.beforeAt(i):journal.afterAt(i);}
    public void complete(boolean changed){
        int i=cursor.peek();
        if(changed)applied.add(journal.coordinateAt(i),journal.beforeAt(i),journal.afterAt(i));
        else skipped++;
        cursor.take();
    }
    public int processed(){return cursor.processed();}
    public int percent(){return cursor.percent();}
    public int changed(){return applied.size();}
    public int skipped(){return skipped;}
    public CompactChangeLog<S> completed(){return applied.build();}
    public CompactChangeLog<S> remaining(){return journal.prefix(cursor.remainingEndExclusive());}
}
