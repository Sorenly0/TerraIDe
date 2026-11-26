import ru.gravityforest.terrainmorph.core.PaintJobProgress;
public final class PaintJobProgressTest {
    public static void main(String[] args) {
        assert PaintJobProgress.workingPercent(0,10)==0;
        assert PaintJobProgress.workingPercent(1,10)==10;
        assert PaintJobProgress.workingPercent(5,10)==50;
        assert PaintJobProgress.workingPercent(10,10)==99;
        assert PaintJobProgress.workingPercent(100,10)==99;
        assert PaintJobProgress.workingPercent(-1,10)==0;
        assert PaintJobProgress.workingPercent(1,0)==0;
        assert PaintJobProgress.totalLayers(4096,16)==135168;
        assert PaintJobProgress.totalLayers(1,1)==3;
        int previous=0;
        for(int n=0;n<=4096;n++) {
            int percent=PaintJobProgress.workingPercent(n,4096);
            assert percent>=previous && percent<=99;
            previous=percent;
        }
        System.out.println("PaintJobProgressTest passed");
    }
}
