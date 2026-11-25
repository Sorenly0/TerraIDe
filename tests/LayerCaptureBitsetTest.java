import java.util.ArrayList;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.*;

/** Confirms row-mask rasterization is an exact substitute for legacy UV scanning. */
public final class LayerCaptureBitsetTest {
    private static void equal(boolean correct, String context) {
        if (!correct) throw new AssertionError(context);
    }
    public static void main(String[] args) {
        Random random = new Random(0x75058B1L);
        LayerCapturePlan old = new LayerCapturePlan(), fast = new LayerCapturePlan();
        int sparse = 0, skipped = 0, dense = 0;
        long cells = 0;
        String[] shapes = {"circle","square","rectangle","oval","diamond"};
        ArrayList<BrushLayerStencil.Layer> shapesToTest = new ArrayList<>();
        for (int radius : new int[]{1,3,6,10,16,24,32,40})
            for (String shape : shapes) {
                BrushLayerStencil stencil = new BrushLayerStencil(shape, radius, Math.max(1,radius / 2));
                for (int normal=-radius;normal<=radius;normal+=Math.max(1,radius/3))
                    shapesToTest.add(stencil.layer(normal));
            }
        for (int trial = 0; trial < 12000; trial++) {
            BrushLayerStencil.Layer layer = shapesToTest.get(random.nextInt(shapesToTest.size()));
            int radius = Math.max(1,layer.halo());
            if (layer.halo() < 0 || layer.packedUv().length==0) continue;
            int halo=layer.halo();
            int normal=random.nextInt(2*radius+1)-radius;
            int axis=random.nextInt(3), sign=random.nextBoolean() ? 1 : -1;
            int x=random.nextInt(40)-20, y=random.nextInt(200)-100, z=random.nextInt(40)-20;
            int low=random.nextInt(150)-100, high=low+random.nextInt(180);
            int influence=random.nextInt(10), threshold=random.nextInt(2*halo+15)-halo-7;
            boolean center=random.nextBoolean();
            long salt=random.nextLong();
            // A deterministic visited predicate, identical in both independent runs.
            LayerPaintCoverage.Visited visited=(a,b,c)-> a + c <= threshold
                    || (((a * 37L + b * 143L + c * 71L + salt) & 31L) == 0);
            int baseline=old.prepare(layer.packedUv(),halo,x,y,z,normal,axis,sign,
                    low,high,influence,center,visited);
            int optimized=fast.prepare(layer,x,y,z,normal,axis,sign,
                    low,high,influence,center,visited);
            equal(baseline==optimized,"mode " + trial + " " + baseline + "/" + optimized);
            if (baseline==LayerCapturePlan.SPARSE) {
                sparse++;
                equal(old.compactLength()==fast.compactLength(),"length " + trial);
                for (int i=0; i<old.compactLength();i++) {
                    equal(old.compactUv()[i]==fast.compactUv()[i],"row order " + trial + " #" + i);
                    int packed=old.compactUv()[i];
                    equal(old.isFresh((short)(packed>>>16),(short)packed,halo)
                            ==fast.isFresh((short)(packed>>>16),(short)packed,halo),"fresh " + trial);
                    cells++;
                }
            } else if (baseline==LayerCapturePlan.SKIP) skipped++;
            else dense++;
        }
        // A separate small sweep covers fast paths with all remaining spans.
        equal(sparse > 350 && skipped > 350 && dense > 350,"insufficient plan coverage");
        System.out.println("LayerCaptureBitsetTest passed: "+sparse+" sparse, "+skipped+
                " skipped, "+dense+" dense; "+cells+" ordered cells");
    }
}
