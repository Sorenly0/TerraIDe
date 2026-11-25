import ru.gravityforest.terrainmorph.core.PaintTickBudget;
public final class PaintTickBudgetFairnessTest {
    public static void main(String[] args) {
        long start=1_000_000_000L, deadline=start+45_000_000L;
        for(int jobs=1;jobs<=16;jobs++) {
            long now=start;
            for(int j=jobs;j>=1;j--) {
                long until=PaintTickBudget.fairJobDeadline(now,deadline,j);
                if(until<now||until>deadline)throw new AssertionError("fair deadline bounds");
                // Model the worst case: each job consumes all of its fair share.
                now=until;
            }
            if(now!=deadline)throw new AssertionError("jobs did not reach ceiling " +jobs);
        }
        if(PaintTickBudget.fairJobDeadline(start,deadline,1)!=deadline)
            throw new AssertionError("single player unchanged");
        if(PaintTickBudget.fairJobDeadline(deadline+1,deadline,2)!=deadline+1)
            throw new AssertionError("exhausted budget");
        if(PaintTickBudget.immediateDeadline(start,start)==start+2_000_000L)
            {} else throw new AssertionError("immediate normal");
        if(PaintTickBudget.immediateDeadline(start,start+45_000_000L)!=start+46_000_000L)
            throw new AssertionError("immediate tick cap");
        if(PaintTickBudget.immediateDeadline(start,start+47_000_000L)!=start+47_000_000L)
            throw new AssertionError("immediate exhausted");
        if(PaintTickBudget.immediateDeadline(0,start)!=start+PaintTickBudget.IMMEDIATE_PAINT_NS)
            throw new AssertionError("startup safe");
        try { PaintTickBudget.fairJobDeadline(start,deadline,0);throw new AssertionError("bad job count"); }
        catch (IllegalArgumentException expected) { }
        long late=start+80_000_000L;
        if(PaintTickBudget.withReserve(late,late,4)!=late+4_000_000L)throw new AssertionError("guaranteed progress");
        if(PaintTickBudget.withReserve(late,late,0)!=late)throw new AssertionError("reserve disabled");
        if(PaintTickBudget.withReserve(late,late,999)!=late+12_000_000L)throw new AssertionError("reserve bounded");
        if(PaintTickBudget.withReserve(deadline,start,4)!=deadline)throw new AssertionError("normal budget unchanged");
        System.out.println("PaintTickBudgetFairnessTest passed");
    }
}
