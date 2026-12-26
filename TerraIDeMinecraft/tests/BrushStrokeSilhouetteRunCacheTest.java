import java.util.List;
import ru.gravityforest.terrainmorph.core.BrushStrokeSilhouette;

/** Rebuilt geometry may change only for the currently edited disconnected run. */
public final class BrushStrokeSilhouetteRunCacheTest {
    public static void main(String[] args) {
        BrushStrokeSilhouette silhouette=new BrushStrokeSilhouette();
        for(int i=0;i<160;i++) {
            silhouette.append(i*20,65,0,1,1,true,"circle",3,3);
            if(i%12==0)silhouette.outline();
        }
        List<BrushStrokeSilhouette.Segment> before=silhouette.outline();
        if(silhouette.runRebuilds()!=160)
            throw new AssertionError("Each run should have been generated exactly once");
        silhouette.outline();
        if(silhouette.runRebuilds()!=160)
            throw new AssertionError("Unchanged outline must reuse its geometry");
        int originalSize=before.size();
        silhouette.append(159*20+2,65,0,1,1,false,"circle",3,3);
        if(silhouette.runRebuilds()!=160)
            throw new AssertionError("Geometry rebuilt during append");
        List<BrushStrokeSilhouette.Segment> after=silhouette.outline();
        if(silhouette.runRebuilds()!=161)
            throw new AssertionError("An edited run should be the only rebuilt run");
        if(after.size()<originalSize-4 || after.isEmpty())
            throw new AssertionError("Outline lost a disconnected run");
        // A different face starts a new run, which must not invalidate old ones.
        silhouette.append(0,65,10,0,-1,true,"circle",3,3);
        silhouette.outline();
        if(silhouette.runRebuilds()!=162)
            throw new AssertionError("Face change rebuilt all previous runs");
        silhouette.clear();
        if(silhouette.runRebuilds()!=0 || silhouette.active() || !silhouette.outline().isEmpty())
            throw new AssertionError("Cache survives clear");
        for(int x=0;x<=100;x++) silhouette.append(x,65,0,1,1,false,"square",8,8);
        var straight=silhouette.outline();
        long tiles=silhouette.tileCount();
        for(int x=99;x>=0;x--) {
            silhouette.append(x,65,0,1,1,false,"square",8,8);
            if(silhouette.outline()!=straight || silhouette.runRebuilds()!=1)
                throw new AssertionError("Retracing unchanged rows rebuilt geometry");
        }
        silhouette.append(0,66,0,1,1,false,"square",8,8);
        if(straight.equals(silhouette.outline()) || silhouette.runRebuilds()!=2
                || silhouette.tileCount()!=tiles)
            throw new AssertionError("A depth-only edit must update the outline");
        System.out.println("PASS: disconnected ghost runs reuse old outlines");
    }
}
