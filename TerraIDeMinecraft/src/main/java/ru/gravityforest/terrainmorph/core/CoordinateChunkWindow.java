package ru.gravityforest.terrainmorph.core;

/**
 * A bounded, ordered lease on the chunk rectangle needed by the current
 * coordinate. World access is supplied by the server-thread adapter.
 * No chunk objects, no waits on futures, and no advancing past missing data.
 */
public final class CoordinateChunkWindow implements AutoCloseable {
    public record Bounds(int minX,int maxX,int minZ,int maxZ) {
        public Bounds {
            if (minX>maxX || minZ>maxZ || ((long)maxX-minX+1)*((long)maxZ-minZ+1)>64)
                throw new IllegalArgumentException("Chunk window exceeds 64 chunks");
        }
        public boolean contains(int x,int z) {
            return x>=minX && x<=maxX && z>=minZ && z<=maxZ;
        }
        public static Bounds around(int x,int z,int radius,int verticalRadius,
                                    int depth,int faceX,int faceZ,int margin) {
            int spanX=radius,spanZ=faceX==0 && faceZ==0?Math.max(radius,verticalRadius):radius;
            int inward=Math.max(0,depth-1);
            return new Bounds((x-spanX-margin-Math.max(0,faceX)*inward)>>4,
                    (x+spanX+margin+Math.max(0,-faceX)*inward)>>4,
                    (z-spanZ-margin-Math.max(0,faceZ)*inward)>>4,
                    (z+spanZ+margin+Math.max(0,-faceZ)*inward)>>4);
        }
    }
    public interface Access {
        void acquire(int x,int z);
        void release(int x,int z);
        boolean loaded(int x,int z);
    }
    private final Access access;
    private final java.util.HashSet<Long> held = new java.util.HashSet<>();
    private Bounds bounds, ahead;
    private boolean checked, ready;
    public CoordinateChunkWindow(Access access) { this.access=java.util.Objects.requireNonNull(access); }
    private static long key(int x,int z) { return ((long)x<<32)|(z&0xffffffffL); }
    public boolean prepare(Bounds next) { return prepare(next,null); }

    /** Hold current and one lookahead rectangle. Readiness only depends on
     * current; loading the next rectangle must not stall the current one. */
    public boolean prepare(Bounds next,Bounds lookahead) {
        boolean moved=!next.equals(bounds);
        if(!moved && java.util.Objects.equals(ahead,lookahead))return false;
        acquire(next);
        if(lookahead!=null)acquire(lookahead);
        var it=held.iterator();
        while(it.hasNext()) {
            long k=it.next();
            int x=(int)(k>>32),z=(int)k;
            if(!next.contains(x,z) && (lookahead==null || !lookahead.contains(x,z))) {
                access.release(x,z);it.remove();
            }
        }
        bounds=next;
        ahead=lookahead;
        if(moved)beginPass();
        return moved;
    }
    private void acquire(Bounds area) {
        for(int z=area.minZ();z<=area.maxZ();z++)for(int x=area.minX();x<=area.maxX();x++){
            long k=key(x,z);
            if(!held.contains(k)){access.acquire(x,z);held.add(k);}
        }
    }
    public void beginPass() { checked=false; ready=false; }
    public boolean ready() {
        if(checked) return ready;
        if(bounds==null) return false;
        checked=true;
        for(int z=bounds.minZ();z<=bounds.maxZ();z++) for(int x=bounds.minX();x<=bounds.maxX();x++)
            if(!access.loaded(x,z)) return false;
        return ready=true;
    }
    public int heldCount() { return held.size(); }
    @Override public void close() {
        var it=held.iterator();
        while(it.hasNext()) {
            long k=it.next();
            access.release((int)(k>>32),(int)k);
            it.remove();
        }
        bounds=null;
        ahead=null;
        beginPass();
    }
}
