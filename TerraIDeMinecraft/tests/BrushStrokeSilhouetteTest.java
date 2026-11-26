import java.util.List;
import ru.gravityforest.terrainmorph.core.BrushStrokeSilhouette;

public final class BrushStrokeSilhouetteTest {
    public static void main(String[] args) {
        int checks=0;
        for(String shape:new String[]{"circle","oval","diamond","square","rectangle"})
            for(int r=1;r<=16;r++) {
                BrushStrokeSilhouette trail=new BrushStrokeSilhouette();
                for(int x=0;x<=24;x++)trail.append(x,70,0,1,1,x==0,shape,r,Math.max(1,r/2));
                List<BrushStrokeSilhouette.Segment> lines=trail.outline();
                if(lines.isEmpty())throw new AssertionError("Empty silhouette: "+shape+" r="+r);
                if(lines!=trail.outline())throw new AssertionError("No cache");
                if(trail.runCount()!=1)throw new AssertionError("Split continuous run");
                for(BrushStrokeSilhouette.Segment edge:lines) {
                    double dx=Math.abs(edge.a().x()-edge.b().x());
                    double dy=Math.abs(edge.a().y()-edge.b().y());
                    double dz=Math.abs(edge.a().z()-edge.b().z());
                    if(!(dx<1e-8 && dz>=1 || dz<1e-8 && dx>=1) || dy>1e-8)
                        throw new AssertionError("Diagonal/spike edge: "+edge+" shape="+shape);
                    if(Math.abs(edge.a().y()-71.023)>1e-7)throw new AssertionError("Wrong face depth");
                    checks++;
                }
            }
        // A 3x3 box swept horizontally produces a 9x3 rectangle, four edges
        // after collinear merging. No visible stamp boundaries or internal grid.
        BrushStrokeSilhouette rectangle=new BrushStrokeSilhouette();
        for(int x=0;x<7;x++)rectangle.append(x,30,0,1,1,x==0,"square",1,1);
        if(rectangle.outline().size()!=4)
            throw new AssertionError("Stamp seams remain: "+rectangle.outline().size());
        rectangle.append(500,30,0,1,1,true,"square",1,1);
        if(rectangle.runCount()!=2 || rectangle.outline().size()!=8)
            throw new AssertionError("Runs connected across gap");
        rectangle.clear();
        if(rectangle.active() || rectangle.tileCount()!=0 || !rectangle.outline().isEmpty())
            throw new AssertionError("Reset leaks preview cells");
        // Surface changes are allowed, but every edge remains parallel to the
        // actual block grid — no diagonal connectors between different heights.
        BrushStrokeSilhouette steep=new BrushStrokeSilhouette();
        for(int i=0;i<20;i++)steep.append(i,30+i/3,0,1,1,i==0,"oval",3,2);
        for(BrushStrokeSilhouette.Segment s:steep.outline()) {
            if(Math.abs(s.a().y()-s.b().y())>1e-8)
                throw new AssertionError("Diagonal bridge across terrain");
            checks++;
        }
        System.out.println("PASS: "+checks+" silhouette edges / no cross-stamp grids or diagonals");
    }
}
