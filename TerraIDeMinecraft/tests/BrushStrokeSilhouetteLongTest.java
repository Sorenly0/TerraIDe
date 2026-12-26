import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import ru.gravityforest.terrainmorph.core.BrushFootprint;
import ru.gravityforest.terrainmorph.core.BrushStrokeSilhouette;

/** Regression checks: preview never silently truncates and overlapping rows keep the exact union. */
public final class BrushStrokeSilhouetteLongTest {
    private record Cell(int x,int z) { }
    private record Edge(int x,int z,boolean horizontal,int normal) { }

    public static void main(String[] args) {
        // A single 513x513 square already exceeds the previous 180,000-cell cutoff.
        BrushStrokeSilhouette huge=new BrushStrokeSilhouette();
        if(!huge.append(0,80,0,1,1,true,"square",256,256))
            throw new AssertionError("Large preview stamp rejected");
        if(huge.tileCount()!=513L*513L || huge.full() || huge.outline().size()!=4)
            throw new AssertionError("Large rectangular footprint unexpectedly truncated");
        if(!huge.append(300,80,0,1,1,false,"square",256,256))
            throw new AssertionError("Long preview continues past original area budget");
        if(huge.tileCount()!=813L*513L || huge.outline().size()!=4)
            throw new AssertionError("Overlapping huge squares don't produce one outer rectangle");
        // Moving by a single block extends the outline even on a huge brush.
        huge.append(301,80,0,1,1,false,"square",256,256);
        if(huge.tileCount()!=814L*513L)
            throw new AssertionError("Nearby brush motion was skipped");

        // Compare exact per-cell exterior edges with a simple reference union.
        Random random=new Random(515151);
        for(String shape:new String[]{"circle","oval","diamond","square","rectangle"}) {
            for(int trial=0;trial<14;trial++) {
                BrushStrokeSilhouette actual=new BrushStrokeSilhouette();
                Map<Cell,Integer> reference=new HashMap<>();
                int r=2+random.nextInt(7), h=2+random.nextInt(7);
                for(int step=0;step<25;step++) {
                    int x=random.nextInt(21)-10;
                    int z=random.nextInt(21)-10;
                    int n=trial%3==0?70:70+random.nextInt(5);
                    actual.append(x,n,z,1,1,step==0,shape,r,h);
                    int rv=BrushFootprint.halfV(shape,r,h);
                    for(int u=-r;u<=r;u++)for(int v=-rv;v<=rv;v++)
                        if(BrushFootprint.contains(shape,u,v,r,h))
                            reference.put(new Cell(x+u,z+v),n);
                    if(actual.tileCount()!=reference.size())throw new AssertionError("union size changed");
                    if(step%5==0)actual.outline();
                }
                Set<Edge> expected=new HashSet<>();
                for(Map.Entry<Cell,Integer> entry:reference.entrySet()) {
                    Cell c=entry.getKey();int n=entry.getValue();
                    if(!reference.containsKey(new Cell(c.x()-1,c.z())))
                        expected.add(new Edge(c.x(),c.z(),false,n));
                    if(!reference.containsKey(new Cell(c.x()+1,c.z())))
                        expected.add(new Edge(c.x()+1,c.z(),false,n));
                    if(!reference.containsKey(new Cell(c.x(),c.z()-1)))
                        expected.add(new Edge(c.x(),c.z(),true,n));
                    if(!reference.containsKey(new Cell(c.x(),c.z()+1)))
                        expected.add(new Edge(c.x(),c.z()+1,true,n));
                }
                Set<Edge> found=new HashSet<>();
                for(BrushStrokeSilhouette.Segment s:actual.outline()) {
                    int normal=(int)Math.round(s.a().y()-1.023);
                    if(Math.abs(s.a().y()-s.b().y())>0.00001)
                        throw new AssertionError("Vertical diagonal");
                    if(s.a().z()==s.b().z()) {
                        int first=(int)Math.round(Math.min(s.a().x(),s.b().x()));
                        int last=(int)Math.round(Math.max(s.a().x(),s.b().x()));
                        for(int x=first;x<last;x++)
                            if(!found.add(new Edge(x,(int)Math.round(s.a().z()),true,normal)))
                                throw new AssertionError("Duplicated horizontal edge");
                    } else if(s.a().x()==s.b().x()) {
                        int first=(int)Math.round(Math.min(s.a().z(),s.b().z()));
                        int last=(int)Math.round(Math.max(s.a().z(),s.b().z()));
                        for(int z=first;z<last;z++)
                            if(!found.add(new Edge((int)Math.round(s.a().x()),z,false,normal)))
                                throw new AssertionError("Duplicated vertical edge");
                    } else throw new AssertionError("Diagonal edge between footprints");
                }
                if(!expected.equals(found)) {
                    Set<Edge> missed=new HashSet<>(expected);missed.removeAll(found);
                    Set<Edge> extra=new HashSet<>(found);extra.removeAll(expected);
                    throw new AssertionError(shape+" trial="+trial+" missing="+missed.size()+" extra="+extra.size()
                            +" first="+(missed.isEmpty()?extra.iterator().next():missed.iterator().next()));
                }
            }
        }
        System.out.println("PASS: unlimited row-interval preview / 70 exact brush unions");
    }
}
