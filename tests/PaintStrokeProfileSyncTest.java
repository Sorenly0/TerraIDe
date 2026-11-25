import ru.gravityforest.terrainmorph.core.PaintStrokeProfile;

public final class PaintStrokeProfileSyncTest {
    public static void main(String[] args) {
        PaintStrokeProfile p=new PaintStrokeProfile(600_000_000L,200_000_000L,8,12,55,900,
                1L,2L,3L,100L,4,95L,5L,80L,2L,8,20_000_000L,4_000_000L);
        if(p.directSamples()!=8 || p.sampledSetMillis()!=20.0
                || p.sampledNotifyMillis()!=4.0)throw new AssertionError("Timing fields");
        if(!p.describe().contains("уведомления клиента 4.0 мс"))throw new AssertionError("Profile description");
        try {
            new PaintStrokeProfile(1,1,1,1,1,1,0,0,0,0,0,0,0,0,0,-1,0,0);
            throw new AssertionError("Negative sample count accepted");
        } catch (IllegalArgumentException expected) { }
        System.out.println("PaintStrokeProfileSyncTest passed");
    }
}
