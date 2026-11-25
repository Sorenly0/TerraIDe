import ru.gravityforest.terrainmorph.core.PaintStrokeProfile;

public final class PaintStrokeProfileStagesTest {
    public static void main(String[] args) {
        PaintStrokeProfile p = new PaintStrokeProfile(
                500_000_000L, 300_000_000L, 6, 7, 100, 200,
                90_000_000L, 160_000_000L, 0L);
        assert p.captureMillis() == 90;
        assert p.applyMillis() == 160;
        assert p.overheadMillis() == 50;
        assert p.otherMillis() == 200;
        assert p.describe().contains("чтение поверхности 90.0 мс");
        PaintStrokeProfile batched = new PaintStrokeProfile(
                500_000_000L,300_000_000L,6,7,100,200,
                90_000_000L,160_000_000L,0L,180L,12);
        assert batched.batchedCandidates()==180;
        assert batched.batchedSections()==12;
        assert batched.describe().contains("пакетных кандидатов 180");
        PaintStrokeProfile old = new PaintStrokeProfile(1,1,1,1,1,1);
        assert old.captureMillis() == 0;
        try {
            new PaintStrokeProfile(1,1,1,1,1,1,-1,0,0);
            throw new AssertionError("negative durations must be rejected");
        } catch (IllegalArgumentException expected) { }
        System.out.println("PaintStrokeProfileStagesTest passed");
    }
}
