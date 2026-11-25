import java.util.HashSet;
import java.util.Set;
import ru.gravityforest.terrainmorph.core.BrushLayerStencil;
import ru.gravityforest.terrainmorph.core.BrushVolume;

public final class BrushLayerStencilTest {
    public static void main(String[] args) {
        long checked = 0;
        for (String shape : new String[]{"circle","oval","diamond","square","rectangle"}) {
            for (int radius=1;radius<=16;radius++) {
                for(int secondary:new int[]{1,5,16}) {
                    BrushLayerStencil stencil=new BrushLayerStencil(shape,radius,secondary);
                    for(int n=-radius;n<=radius;n++) {
                        BrushLayerStencil.Layer layer=stencil.layer(n);
                        Set<Integer> unique=new HashSet<>();
                        for(int packed:layer.packedUv()) {
                            if(!unique.add(packed)) throw new AssertionError("duplicate");
                            int u=BrushLayerStencil.u(packed),v=BrushLayerStencil.v(packed);
                            if(!BrushVolume.contains(shape,u,v,n,radius,secondary))
                                throw new AssertionError("wrong point");
                        }
                        int expected=0;
                        for(int v=-layer.halo();v<=layer.halo();v++)for(int u=-layer.halo();u<=layer.halo();u++)
                            if(BrushVolume.contains(shape,u,v,n,radius,secondary))expected++;
                        if(layer.size()!=expected)throw new AssertionError(shape+" "+radius+" "+secondary+" "+n);
                        checked++;
                    }
                }
            }
        }
        BrushLayerStencil a=BrushLayerStencil.cached("circle",16,8);
        if(a!=BrushLayerStencil.cached("circle",16,8))throw new AssertionError("cache miss");
        System.out.println("BrushLayerStencilTest OK " + checked + " layers");
    }
}
