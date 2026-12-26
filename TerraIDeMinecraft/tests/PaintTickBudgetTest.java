import ru.gravityforest.terrainmorph.core.PaintTickBudget;

public final class PaintTickBudgetTest {
    public static void main(String[] args) {
        long start=1_000_000_000L;
        long now=start;
        long direct=PaintTickBudget.deadline(start,now,true);
        long filtered=PaintTickBudget.deadline(start,now,false);
        if(direct-start!=43_000_000L || filtered-start!=40_000_000L)throw new AssertionError();
        now=start+20_000_000L;
        if(PaintTickBudget.deadline(start,now,true)!=start+46_000_000L)throw new AssertionError();
        if(PaintTickBudget.deadline(start,start+48_000_000L,true)!=start+48_000_000L)throw new AssertionError();
        if(PaintTickBudget.hasBudget(start+5,start+5))throw new AssertionError();
        if(System.getProperty("terraide.paint.reserveMs")==null &&
                PaintTickBudget.paintDeadline(start,start+48_000_000L,true)!=start+48_000_000L)
            throw new AssertionError("default reserve overran the tick");
        long deadline=start+46_000_000L;
        if(PaintTickBudget.fitsNextLayer(deadline,deadline-100,150)
                || PaintTickBudget.fitsNextLayer(deadline,deadline,0)
                || !PaintTickBudget.fitsNextLayer(deadline,deadline-100,99))
            throw new AssertionError("layer guard");
        System.out.println("PaintTickBudgetTest passed");
    }
}
