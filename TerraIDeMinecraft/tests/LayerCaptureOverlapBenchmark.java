import java.util.HashSet;
import java.util.Set;
import ru.gravityforest.terrainmorph.core.BrushLayerStencil;
import ru.gravityforest.terrainmorph.core.LayerCapturePlan;

/** Geometry-only benchmark: counts Java stencil iterations, not Minecraft FPS. */
public final class LayerCaptureOverlapBenchmark {
    private static long position(int x,int y,int z) {
        return (long)(x & 0x3ffffff) << 38 | (long)(z & 0x3ffffff) << 12 | (long)(y & 0xfff);
    }
    public static void main(String[] args) {
        int radius=16;
        BrushLayerStencil stencil=BrushLayerStencil.cached("circle",radius,radius);
        Set<Long> old=new HashSet<>();
        for(int n=-radius;n<=radius;n++)for(int packed:stencil.layer(n).packedUv())
            old.add(position(BrushLayerStencil.u(packed),n,BrushLayerStencil.v(packed)));
        for (int influence:new int[]{0,1,3,6,10}) {
            LayerCapturePlan plan=new LayerCapturePlan();
            int legacy=0,planned=0,skipped=0,sparse=0,dense=0;
            for(int n=-radius;n<=radius;n++) {
                BrushLayerStencil.Layer layer=stencil.layer(n);
                int[] uv=layer.packedUv();
                if(uv.length==0)continue;
                int mode=plan.prepare(uv,layer.halo(),1,0,0,n,1,1,-64,319,
                        influence,false,(x,y,z)->old.contains(position(x,y,z)));
                if(mode==LayerCapturePlan.SKIP) {skipped++;continue;}
                legacy+=uv.length;
                if(mode==LayerCapturePlan.SPARSE) {planned+=plan.compactLength();sparse++;}
                else {planned+=uv.length;dense++;}
            }
            if (planned>legacy) throw new AssertionError("Plan did more work");
            System.out.printf("kernel halo %2d: stencil iterations %5d -> %5d (%.1f%% fewer), %d sparse, %d dense, %d skipped layers%n",
                    influence,legacy,planned,100.0*(legacy-planned)/Math.max(1,legacy),sparse,dense,skipped);
        }
    }
}
