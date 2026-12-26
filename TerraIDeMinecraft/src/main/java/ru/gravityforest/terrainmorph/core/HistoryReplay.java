package ru.gravityforest.terrainmorph.core;
/** Ordered replay and successful subset of an immutable journal. A missing
 * chunk or exception must not consume the next entry. */
public final class HistoryReplay<S> {
    private final CompactChangeLog<S> journal;
    private final HistoryBatchCursor cursor;
    private java.util.BitSet conflicts;
    private final boolean undo;
    private int skipped;
    public HistoryReplay(CompactChangeLog<S> journal,boolean undo){
        this.journal=java.util.Objects.requireNonNull(journal);this.undo=undo;
        cursor=new HistoryBatchCursor(journal.size());
    }
    public boolean hasNext(){return cursor.hasNext();}
    public long coordinate(){return journal.coordinateAt(cursor.peek());}
    public S expected(){int i=cursor.peek();return undo?journal.afterAt(i):journal.beforeAt(i);}
    public S target(){int i=cursor.peek();return undo?journal.beforeAt(i):journal.afterAt(i);}
    public void complete(boolean changed){
        int i=cursor.take();
        if(!changed){
            if(conflicts==null)conflicts=new java.util.BitSet(journal.size());
            conflicts.set(i);
            skipped++;
        }
    }
    public int processed(){return cursor.processed();}
    public int percent(){return cursor.percent();}
    public int changed(){return processed()-skipped;}
    public int skipped(){return skipped;}
    public CompactChangeLog<S> completed(){
        // A successful full replay already owns exactly the desired entries
        // in reverse order. Copy only a partial or conflicting subset.
        if(!hasNext() && skipped==0)return journal.reversed();
        var result=new CompactChangeLog.Builder<S>(changed());
        int first=cursor.remainingEndExclusive();
        for(int i=journal.size()-1;i>=first;i--){
            if(conflicts!=null && conflicts.get(i))continue;
            result.add(journal.coordinateAt(i),journal.beforeAt(i),journal.afterAt(i));
        }
        return result.build();
    }
    public CompactChangeLog<S> remaining(){return journal.prefix(cursor.remainingEndExclusive());}
}
