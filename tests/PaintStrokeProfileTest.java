import ru.gravityforest.terrainmorph.core.PaintStrokeProfile;

public final class PaintStrokeProfileTest {
    public static void main(String[] args) {
        PaintStrokeProfile p = new PaintStrokeProfile(600_000_000L,260_000_000L,8,12,300,1500);
        if(p.elapsedMillis()!=600 || p.workMillis()!=260 || p.otherMillis()!=340)throw new AssertionError();
        if(!p.describe().contains("изменений 1500"))throw new AssertionError();
        System.out.println("PaintStrokeProfileTest passed");
    }
}
