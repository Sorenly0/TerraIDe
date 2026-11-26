import java.util.ArrayList;
import java.util.List;
import ru.gravityforest.terrainmorph.core.WorldPreviewPlan;

public final class WorldPreviewPlanFastTest {
    public static void main(String[] args) {
        for(int radius=0;radius<=300;radius++)for(int stride=1;stride<=64;stride++) {
            List<Integer> old=new ArrayList<>(), fast=new ArrayList<>();
            for(int u=-radius;u<=radius;u++)if(u%stride==0)old.add(u);
            for(int u=WorldPreviewPlan.firstSampleCoordinate(radius,stride);u<=radius;u+=stride)fast.add(u);
            if(!old.equals(fast)) throw new AssertionError("radius="+radius+", stride="+stride);
        }
        int radius=256, stride=WorldPreviewPlan.stride(radius,WorldPreviewPlan.MAX_VISIBLE_CELLS);
        int visits=0;
        for(int u=WorldPreviewPlan.firstSampleCoordinate(radius,stride);u<=radius;u+=stride)visits++;
        if(visits*visits>=1000 || (2*radius+1)*(2*radius+1)<250000)
            throw new AssertionError("large brush did not skip enough work");
        System.out.println("WorldPreviewPlanFastTest OK; candidate visits " + visits*visits);
    }
}
