import ru.gravityforest.terrainmorph.core.BiomeEnvironmentCache;
import ru.gravityforest.terrainmorph.core.NatureEnvironment;

public final class BiomeEnvironmentCacheTest {
    public static void main(String[] args) {
        int[] reads = {0};
        int[] classifications = {0};
        // Deliberately alternate different biomes inside the same 4x4x4 region.
        BiomeEnvironmentCache<String> cache = new BiomeEnvironmentCache<>(
                (x,y,z) -> {reads[0]++; return (x & 1) == 0 ? "minecraft:desert" : "minecraft:old_growth_pine_taiga";},
                id -> {classifications[0]++; return NatureEnvironment.fromBiome(id);});
        for (int iteration=0;iteration<100;iteration++) {
            for(int x=0;x<4;x++) {
                String actual=cache.resolve(x,1,1,"auto");
                String expected=(x&1)==0?"desert":"taiga";
                if(!expected.equals(actual))throw new AssertionError("Biome sampling changed near cell boundary");
            }
        }
        if(reads[0]!=400)throw new AssertionError("Auto mode must sample exact coordinates");
        if(classifications[0]!=2 || cache.cachedBiomes()!=2)
            throw new AssertionError("Biome classification must be reused");
        for(int i=0;i<100;i++) {
            if(!"forest".equals(cache.resolve(i,i,i,"forest")))throw new AssertionError();
        }
        if(reads[0]!=400)throw new AssertionError("Explicit environment must avoid world reads");
        cache.clear();
        if(cache.cachedBiomes()!=0)throw new AssertionError("Clear did not reset classification");
        if(!"desert".equals(cache.resolve(0,0,0,"auto")) || classifications[0]!=3)
            throw new AssertionError("Miss after clear not reclassified");
        System.out.println("BiomeEnvironmentCacheTest passed");
    }
}
