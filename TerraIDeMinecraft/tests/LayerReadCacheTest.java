import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.LayerReadCache;

/** Exercise collisions, null results, epoch reset and adjacent surface scans. */
public final class LayerReadCacheTest {
    private record Pos(int x,int y,int z) { }
    private static long key(int x,int y,int z) {
        return ((long)(x & 0x3ffffff) << 38)
                | ((long)(z & 0x3ffffff) << 12) | (y & 0xfffL);
    }
    public static void main(String[] args) {
        Random random = new Random(0x7850FA4L);
        Map<Long,String> world = new HashMap<>();
        int[] readCounter = { 0 };
        LayerReadCache<Pos,String> cache = new LayerReadCache<>(p -> {
            readCounter[0]++;
            return world.get(key(p.x,p.y,p.z));
        });
        int compared = 0;
        for (int epoch=0; epoch<160; epoch++) {
            cache.reset();
            // Changes made in a previous layer must NOT be visible through cache.
            for (int i=0;i<300;i++) {
                int x=random.nextInt(61)-30,z=random.nextInt(61)-30,y=random.nextInt(12)-5;
                long k=key(x,y,z);
                if ((i&7)==0) world.remove(k); else world.put(k,"b"+epoch+"/"+i);
            }
            for (int i=0;i<8000;i++) {
                int x=random.nextInt(61)-30,z=random.nextInt(61)-30,y=random.nextInt(12)-5;
                Pos p = new Pos(x,y,z);
                long k=key(x,y,z);
                String actual=cache.read(k,p);
                String expected=world.get(k);
                assert java.util.Objects.equals(actual, expected):"stale state in epoch "+epoch;
                compared++;
            }
        }
        cache.reset();
        int before = readCounter[0];
        // A natural-surface observation reads overlapping 3x3 neighborhoods.
        for (int z=0;z<30;z++) for (int x=0;x<30;x++)
            for (int dz=-1;dz<=1;dz++) for (int dx=-1;dx<=1;dx++) {
                int xx=x+dx,zz=z+dz;
                cache.read(key(xx,65,zz),new Pos(xx,65,zz));
            }
        int reads = readCounter[0]-before;
        int directReads=30*30*9;
        assert reads < directReads / 3 : "Expected neighbor read reuse, got "+reads;
        assert cache.hits() > 0;
        // Colliding reads always fall through to the real reader, not an unrelated value.
        cache.reset();
        for(int n=0;n<30000;n++) {
            int x=n*37-1000000, z=n*43-1000000;
            String expected=world.get(key(x,65,z));
            assert java.util.Objects.equals(expected,cache.read(key(x,65,z),new Pos(x,65,z)));
        }
        System.out.println("LayerReadCacheTest OK: "+compared+" randomized reads; natural scan "
                + directReads+" -> "+reads+" real reads");
    }
}
