import ru.gravityforest.terrainmorph.core.ChunkReadCache;

public final class ChunkReadCacheCollisionTest {
    public static void main(String[] args) {
        ChunkReadCache cache = new ChunkReadCache();
        final int[] calls = {0};
        ChunkReadCache.Probe probe=(x,z)->{
            calls[0]++;
            return ((x * 31) ^ (z * 17)) % 7 != 0;
        };
        for(int pass=0;pass<20;pass++) {
            cache.reset();
            int firstCalls=calls[0];
            for(int i=0;i<40;i++) {
                int x=16*(i-20), z=16*(i-20);
                boolean expected=(((i-20)*31)^((i-20)*17))%7 != 0;
                assert cache.isLoaded(x,z,probe)==expected;
            }
            int uniqueCalls=calls[0]-firstCalls;
            // Repeating a subset must not require any new chunk queries.
            for(int i=0;i<40;i++) {
                int x=16*(i-20), z=16*(i-20);
                assert cache.isLoaded(x,z,probe)==((((i-20)*31)^((i-20)*17))%7 != 0);
            }
            assert calls[0]-firstCalls==uniqueCalls:
                    "diagonal chunks collide and trigger extra world queries";
        }
        System.out.println("ChunkReadCacheCollisionTest passed");
    }
}
