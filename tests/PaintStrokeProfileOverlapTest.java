import ru.gravityforest.terrainmorph.core.PaintStrokeProfile;
public final class PaintStrokeProfileOverlapTest {
    public static void main(String[] args) {
        PaintStrokeProfile p=new PaintStrokeProfile(123_000_000L,20_000_000L,2,6,110,350,
                4_000_000L,10_000_000L,0,0,0,0,0,0,0,0,0L,0L,0,0L,95L);
        if(p.skippedCoveredLayers()!=95||!p.describe().contains("перекрытых слоёв 95"))
            throw new AssertionError("coverage count not persisted");
        PaintStrokeProfile old=new PaintStrokeProfile(123_000_000L,20_000_000L,2,6,110,350,
                4_000_000L,10_000_000L,0,0,0,0,0,0,0,0,0L,0L,0,0L);
        if(old.skippedCoveredLayers()!=0)throw new AssertionError("old constructor");
        try {new PaintStrokeProfile(1,1,1,1,1,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,-1);
            throw new AssertionError("negative counter");}
        catch(IllegalArgumentException expected) { }
        System.out.println("PaintStrokeProfileOverlapTest passed");
    }
}
