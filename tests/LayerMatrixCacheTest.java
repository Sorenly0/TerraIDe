import ru.gravityforest.terrainmorph.core.LayerMatrixCache;

public final class LayerMatrixCacheTest {
    public static void main(String[] args) {
        LayerMatrixCache cache = new LayerMatrixCache();
        cache.prepare(17,false);
        int[][] first = cache.rgb();
        assert cache.samples() == first;
        cache.rgb()[4][5] = 0x00AAFFFF;
        cache.heights()[3][1] = 5;
        cache.prepare(17,true);
        assert cache.rgb() == first : "Same dimensions should reuse storage";
        assert cache.samples() != first;
        assert cache.rgb()[4][5] == -1 : "Previous layer RGB must not leak";
        assert cache.heights()[3][1] == 0 : "Previous layer depth must not leak";
        assert cache.samples()[4][5] == -1;
        cache.samples()[4][5] = 0x00010001;
        cache.prepare(17,true);
        assert cache.samples()[4][5] == -1;
        cache.prepare(17,false);
        assert cache.samples() == first : "Sample alias restored when disabled";
        cache.prepare(9,true);
        assert cache.rgb() != first : "Resize must replace matrices";
        assert cache.rgb().length == 9 && cache.rgb()[0].length == 9;
        boolean rejected=false;
        try {cache.prepare(0,false);}catch(IllegalArgumentException ex) {rejected=true;}
        assert rejected;
        System.out.println("LayerMatrixCacheTest passed");
    }
}
