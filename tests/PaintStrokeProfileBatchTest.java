import ru.gravityforest.terrainmorph.core.PaintStrokeProfile;

public final class PaintStrokeProfileBatchTest {
    public static void main(String[] args) {
        PaintStrokeProfile profile=new PaintStrokeProfile(
                400_000_000L, 300_000_000L, 4, 10, 100, 1000,
                50_000_000L, 50_000_000L, 150_000_000L,
                880L, 12, 850L, 18L);
        assert profile.batchedWrites()==850L;
        assert profile.batchedConflicts()==18L;
        assert profile.describe().contains("успешных пакетных записей 850");
        assert profile.describe().contains("конфликтов состояния 18");
        PaintStrokeProfile old=new PaintStrokeProfile(1,1,1,1,1,1,
                0,0,0,10,2);
        assert old.batchedWrites()==0 && old.batchedConflicts()==0;
        try {
            new PaintStrokeProfile(1,1,1,1,1,1,0,0,0,1,1,-1,0);
            throw new AssertionError("negative writes accepted");
        } catch (IllegalArgumentException expected) { }
        System.out.println("PaintStrokeProfileBatchTest passed");
    }
}
