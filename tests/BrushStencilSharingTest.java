import ru.gravityforest.terrainmorph.core.*;
public final class BrushStencilSharingTest {
    public static void main(String[] args) {
        long logical=0, stored=0;
        for(String shape:new String[]{"square","rectangle","circle","oval","diamond"}) {
            BrushLayerStencil s=new BrushLayerStencil(shape,16,9);
            java.util.Set<BrushLayerStencil.Layer> unique=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for(int n=-16;n<=16;n++){
                BrushLayerStencil.Layer layer=s.layer(n);
                if(layer!=s.layer(-n))throw new AssertionError("symmetry not shared");
                if((shape.equals("square")||shape.equals("rectangle"))&&layer!=s.layer(0))throw new AssertionError("box not shared");
                logical+=layer.size();if(unique.add(layer))stored+=layer.size();
            }
        }
        if(stored>=logical/2)throw new AssertionError("not compact");
        System.out.println("BrushStencilSharingTest OK: "+logical+" logical offsets, "+stored+" stored offsets");
    }
}
