import java.util.ArrayList;
import java.util.List;
import ru.gravityforest.terrainmorph.core.PendingPaintStroke;
import ru.gravityforest.terrainmorph.core.PaintStrokeTransfer;
import ru.gravityforest.terrainmorph.core.StrokeUploadPlan;
import ru.gravityforest.terrainmorph.core.PaintTickBudget;

public final class LongStrokeIntakeTest {
    private record Point(int x,int y,int z) { }
    private static void check(boolean condition,String message) {
        if(!condition) throw new AssertionError(message);
    }
    private static boolean valid(Point p,double eyeX) {
        return p.y>=-64 && p.y<=319 && PendingPaintStroke.withinReach(p.x,p.y,p.z,eyeX,65.5,0.5,768);
    }
    public static void main(String[] args) {
        // Fly 4,000 blocks, sending partial batches while drawing. At release
        // the first point is no longer in range but all validated points survive.
        PendingPaintStroke<Point,String> stroke=new PendingPaintStroke<>("overworld");
        List<Point> path=new ArrayList<>();
        int sent=0;
        for(int tick=0;tick<200;tick++) {
            int start=tick*20;
            for(int x=start;x<start+20;x++)path.add(new Point(x,64,0));
            int end=StrokeUploadPlan.nextAvailableChunkEnd(sent,path.size());
            check(end==path.size(),"short fragment was not sent");
            final double eye=start+20.5;
            stroke.append("overworld",path.subList(sent,end),p->valid(p,eye));
            sent=end;
        }
        check(!valid(path.getFirst(),4000.5),"old release-time check must reject the start");
        stroke.append("overworld",List.of(),p->valid(p,4000.5));
        check(stroke.accepted().equals(path),"long flight lost points");
        check(stroke.received()==4000 && stroke.rejected()==0,"flight counts");
        // Single invalid point or invalid height does not erase a valid stroke.
        var partial=new PendingPaintStroke<Point,String>("overworld");
        partial.append("overworld",List.of(new Point(0,64,0),new Point(900,64,0),
                new Point(1,64,0),new Point(2,400,0)),p->valid(p,0.5));
        check(partial.accepted().equals(List.of(new Point(0,64,0),new Point(1,64,0))),"valid points lost");
        check(partial.rejected()==2 && partial.received()==4,"rejections");
        // Cap remains global, including rejected points. Never execute a tail
        // after an overflow or a world switch.
        var capped=new PendingPaintStroke<Point,String>("overworld");
        List<Point> packet=java.util.Collections.nCopies(PaintStrokeTransfer.CHUNK_SIZE,new Point(0,64,0));
        for(int i=0;i<PaintStrokeTransfer.MAX_STAMPS/packet.size();i++)
            capped.append("overworld",packet,p->true);
        check(capped.accepted().size()==PaintStrokeTransfer.MAX_STAMPS,"exact cap");
        capped.append("overworld",List.of(new Point(1,64,0)),p->true);
        capped.append("overworld",List.of(new Point(2,64,0)),p->true);
        check(capped.failure()==PendingPaintStroke.Failure.LIMIT && capped.accepted().isEmpty(),"overflow suffix");
        var worldChanged=new PendingPaintStroke<Point,String>("overworld");
        worldChanged.append("overworld",packet,p->true);
        worldChanged.append("nether",List.of(),p->true);
        check(worldChanged.failure()==PendingPaintStroke.Failure.WORLD_CHANGED && worldChanged.accepted().isEmpty(),"dimension safety");
        var busy=new PendingPaintStroke<Point,String>("overworld");
        busy.invalidate(PendingPaintStroke.Failure.BUSY);
        busy.append("overworld",packet,p->true);
        check(busy.accepted().isEmpty() && busy.failure()==PendingPaintStroke.Failure.BUSY,"busy suffix");
        // Stationary-camera full upload, all fragments preserve exact order.
        var stationary=new PendingPaintStroke<Integer,String>("overworld");
        List<Integer> seq=new ArrayList<>();
        for(int i=0;i<PaintStrokeTransfer.MAX_STAMPS;i++)seq.add(i);
        for(int i=0;i<seq.size();) {
            int end=StrokeUploadPlan.nextAvailableChunkEnd(i,seq.size());
            stationary.append("overworld",seq.subList(i,end),p->true);
            i=end;
        }
        check(stationary.accepted().equals(seq),"maximum length lost order");
        for(int i=0;i<8;i++)check(!PaintTickBudget.needsRescue(i),"early rescue");
        check(PaintTickBudget.needsRescue(8),"starvation not detected");
        System.out.println("LongStrokeIntakeTest passed: 4,000-block flight, 32,768 stamps, partial rejection, limits, dimensions and starvation");
    }
}
