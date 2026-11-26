import ru.gravityforest.terrainmorph.core.VanillaWriteSampler;
import ru.gravityforest.terrainmorph.core.PaintStrokeProfile;

public final class VanillaWriteSamplerTest {
    public static void main(String[] args) {
        VanillaWriteSampler samples=new VanillaWriteSampler();
        for(int i=0;i<64000;i++) {
            if(samples.shouldSampleWrite()) samples.recordSample(100_000L);
        }
        if(samples.attempts()!=64000 || samples.samples()!=1000
                || samples.estimatedNanos()!=6_400_000_000L)
            throw new AssertionError("Wrong extrapolation: "+samples.estimatedNanos());
        VanillaWriteSampler empty=new VanillaWriteSampler();
        if(empty.estimatedNanos()!=0 || empty.samples()!=0)throw new AssertionError();
        if(!empty.shouldSampleWrite())throw new AssertionError("First write must be timed");
        empty.recordSample(-12L);
        if(empty.estimatedNanos()!=0)throw new AssertionError("Negative timer reading");
        PaintStrokeProfile p=new PaintStrokeProfile(1,1,1,1,1,1,
                0,0,0,0,0,0,0,0,0,0,0,0,42,321_000_000L);
        if(!p.describe().contains("обычная запись setBlockState")
                || !p.describe().contains("321.0 мс"))throw new AssertionError(p.describe());
        System.out.println("VanillaWriteSamplerTest OK");
    }
}
