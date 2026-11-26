import java.util.ArrayList;
import java.util.List;
import ru.gravityforest.terrainmorph.core.GradientStrokeProgress;
import ru.gravityforest.terrainmorph.core.GradientDither;

public final class GradientStrokeProgressTest {
    public static void main(String[] args) {
        List<GradientStrokeProgress.Point> points=new ArrayList<>();
        for(int i=0;i<=1000;i++)points.add(new GradientStrokeProgress.Point(i,12,0,1));
        double[] progress=GradientStrokeProgress.of(points,16);
        if(progress.length!=1001 || progress[0]!=0.0 || progress[1000]!=1.0)
            throw new AssertionError("Full stroke must be normalized");
        if(Math.abs(progress[500]-0.5)>0.0001)throw new AssertionError("Midpoint must be 50%");
        List<Integer> weights=List.of(13,13,13,13,12,12,12,12);
        int[] counts=new int[8];
        for(double fraction:progress){
            double influence=GradientStrokeProgress.influence(fraction,1.0);
            int index=GradientDither.index(influence,weights,0,0,0,0);
            counts[index]++;
        }
        for(int count:counts) {
            if(count<105 || count>148)throw new AssertionError("Uneven full-stroke step: "+count);
        }
        List<GradientStrokeProgress.Point> interrupted=List.of(
                new GradientStrokeProgress.Point(0,0,0,1),
                new GradientStrokeProgress.Point(2,0,0,1),
                new GradientStrokeProgress.Point(150,0,0,1),
                new GradientStrokeProgress.Point(152,0,0,1));
        double[] disjoint=GradientStrokeProgress.of(interrupted,16);
        if(disjoint[1]!=disjoint[2])throw new AssertionError("Jump must not add air distance");
        System.out.println("GradientStrokeProgressTest OK");
    }
}
