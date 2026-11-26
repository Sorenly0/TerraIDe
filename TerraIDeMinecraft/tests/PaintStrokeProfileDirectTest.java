import ru.gravityforest.terrainmorph.core.PaintStrokeProfile;

public final class PaintStrokeProfileDirectTest {
    public static void main(String[] args) {
        PaintStrokeProfile p=new PaintStrokeProfile(1_000_000,500_000,1,10,20,30,
                50,50,50,45,2,40,1,28,12);
        if(p.directChunkWrites()!=28 || p.directChunkFallbacks()!=12)
            throw new AssertionError("Direct write metrics missing");
        if(!p.describe().contains("прямых записей чанка 28")
                || !p.describe().contains("откатов к обычной записи 12"))
            throw new AssertionError("Direct write metrics not exposed");
        boolean rejected=false;
        try {
            new PaintStrokeProfile(1,1,1,1,1,1,0,0,0,1,1,1,1,-1,0);
        } catch(IllegalArgumentException expected) { rejected=true; }
        if(!rejected)throw new AssertionError("Negative direct count accepted");
        System.out.println("PaintStrokeProfileDirectTest passed");
    }
}
