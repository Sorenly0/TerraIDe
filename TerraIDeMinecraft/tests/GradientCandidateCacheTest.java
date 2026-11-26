import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import ru.gravityforest.terrainmorph.client.GradientCandidateCache;
import ru.gravityforest.terrainmorph.core.GradientHelp;

public final class GradientCandidateCacheTest {
    public static void main(String[] args) {
        GradientCandidateCache cache=new GradientCandidateCache();
        AtomicInteger scans=new AtomicInteger();
        Object worldA=new Object(),worldB=new Object();
        java.util.function.Supplier<List<GradientHelp.Sample>> supplier=()-> {
            scans.incrementAndGet();
            return List.of(new GradientHelp.Sample("stone",0x888888,0.1));
        };
        GradientCandidateCache.Key first = new GradientCandidateCache.Key("all","only",java.util.Set.of("stone"),false,1);
        GradientCandidateCache.Key changed = new GradientCandidateCache.Key("all","only",java.util.Set.of("stone"),false,2);
        cache.resolve(first,worldA,supplier);
        cache.resolve(first,worldA,supplier);
        if(scans.get()!=1)throw new AssertionError("RGB drag rebuilt catalog");
        cache.resolve(changed,worldA,supplier);
        cache.resolve(changed,worldB,supplier);
        if(scans.get()!=3)throw new AssertionError("world/revision not invalidated");
        cache.clear();
        cache.resolve(changed,worldB,supplier);
        if(scans.get()!=4)throw new AssertionError("close not invalidated");
        System.out.println("GradientCandidateCacheTest OK");
    }
}
