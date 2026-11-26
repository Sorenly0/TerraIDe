import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import ru.gravityforest.terrainmorph.core.WorldPreviewHeightCache;

/** Ensures the preview's short-lived coordinate memo returns exact heights. */
public final class WorldPreviewHeightCacheTest {
    private static int height(int x,int y,int z) {
        return Math.floorMod(x*31+y*17+z*13, 75)-30;
    }
    public static void main(String[] args) {
        WorldPreviewHeightCache cache=new WorldPreviewHeightCache();
        AtomicInteger computations=new AtomicInteger();
        WorldPreviewHeightCache.Probe probe=(x,y,z)->{
            computations.incrementAndGet();
            return height(x,y,z);
        };
        Random random=new Random(74040L);
        // Includes negative coordinates, multiple Y heights at the same X/Z,
        // hash collisions and several index growths.
        for(int i=0;i<50_000;i++) {
            int x=random.nextInt(1001)-500;
            int z=random.nextInt(1001)-500;
            int y=random.nextInt(160)-64;
            int result=cache.get(x,y,z,probe);
            if(result!=height(x,y,z))throw new AssertionError("Bad height at "+x+","+y+","+z);
        }
        int scanned=computations.get();
        if(scanned!=cache.size())throw new AssertionError("Duplicate coordinates were scanned again");
        int count=0;
        for(int x=-21;x<=21;x++)for(int z=-21;z<=21;z++) {
            int y=-3;
            int expected=height(x,y,z);
            if(cache.get(x,y,z,probe)!=expected)throw new AssertionError("Cache lookup mismatch");
            if(cache.get(x,y,z,probe)!=expected)throw new AssertionError("Cache repeat mismatch");
            count++;
        }
        int afterFirst=computations.get();
        for(int x=-21;x<=21;x++)for(int z=-21;z<=21;z++)cache.get(x,-3,z,probe);
        if(computations.get()!=afterFirst)throw new AssertionError("Repeated previews were recomputed");
        int previous=cache.get(-123,71,123,probe);
        if(previous!=height(-123,71,123) || cache.get(-123,72,123,probe)!=height(-123,72,123))
            throw new AssertionError("Height-dependent cache key was lost");
        System.out.println("PASS: preview height cache: "+cache.size()+" coordinates / "+count+" repeated columns");
    }
}
