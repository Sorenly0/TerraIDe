import ru.gravityforest.terrainmorph.core.StrokeUploadPlan;
import ru.gravityforest.terrainmorph.core.PaintStrokeTransfer;

public final class StrokeUploadPlanTest {
    public static void main(String[] args) {
        int step=PaintStrokeTransfer.CHUNK_SIZE;
        for(int captured=0;captured<=PaintStrokeTransfer.MAX_STAMPS;captured++) {
            int uploaded=0;
            while(true) {
                int next=StrokeUploadPlan.nextFullChunkEnd(uploaded,captured);
                if(next==uploaded)break;
                if(next-uploaded!=step)throw new AssertionError("Non-full pre-upload");
                uploaded=next;
            }
            if(StrokeUploadPlan.unsent(uploaded,captured)!=captured%step)
                throw new AssertionError("Missing/duplicated stamps");
        }
        if(StrokeUploadPlan.nextFullChunkEnd(0,511)!=0)throw new AssertionError();
        if(StrokeUploadPlan.nextFullChunkEnd(0,512)!=512)throw new AssertionError();
        if(StrokeUploadPlan.nextFullChunkEnd(512,512)!=512)throw new AssertionError();
        System.out.println("StrokeUploadPlanTest passed");
    }
}
