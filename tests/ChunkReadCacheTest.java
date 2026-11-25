import ru.gravityforest.terrainmorph.core.ChunkReadCache;

public final class ChunkReadCacheTest {
    public static void main(String[] args) {
        ChunkReadCache cache = new ChunkReadCache();
        final int[] calls = {0};
        ChunkReadCache.Probe probe = (cx,cz) -> { calls[0]++; return cx >= 0; };
        for (int z=0;z<16;z++) for (int x=0;x<16;x++)
            assert cache.isLoaded(x,z,probe);
        assert calls[0] == 1 : "One chunk should require one query, got " + calls[0];
        for (int z=-16;z<0;z++) for (int x=-16;x<0;x++)
            assert !cache.isLoaded(x,z,probe);
        assert calls[0] == 2 : "Negative coordinates must map to one chunk";
        assert cache.isLoaded(16,15,probe);
        assert calls[0] == 3;
        final int[] mutable = {0};
        ChunkReadCache.Probe changing = (cx,cz) -> { mutable[0]++;return mutable[0] > 1; };
        cache.reset();
        assert !cache.isLoaded(0,0,changing);
        assert !cache.isLoaded(15,15,changing);
        assert mutable[0] == 1;
        cache.reset();
        assert cache.isLoaded(0,0,changing) : "Reset must invalidate stale chunk state";
        assert mutable[0] == 2;
        for (int cx=-80;cx<80;cx++) for (int cz=-40;cz<40;cz++) {
            boolean actual=cache.isLoaded(cx<<4,cz<<4,probe);
            assert actual == (cx>=0) : "Cache collision must not return wrong result";
        }
        System.out.println("ChunkReadCacheTest passed");
    }
}
