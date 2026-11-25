import java.util.List;
import ru.gravityforest.terrainmorph.core.GradientDither;

public final class GradientSpatialBlendTest {
    public static void main(String[] args) {
        List<Integer> weights=List.of(10,20,30,40);
        int[] expected={0,1,2,3};
        double[] progress={0.01,0.20,0.45,0.80};
        for(int i=0;i<expected.length;i++) {
            int index=GradientDither.indexAtProgress(progress[i],weights,0,123,47,-20);
            if(index!=expected[i])throw new AssertionError("Wrong weighted band at "+progress[i]+": "+index);
        }
        for(int x=-40;x<40;x++)for(int y=-6;y<6;y++) {
            int a=GradientDither.indexAtProgress(0.31,weights,80,x,y,34);
            int b=GradientDither.indexAtProgress(0.31,weights,80,x,y,34);
            if(a!=b || a<0 || a>3)throw new AssertionError("Unstable spatial blending");
            double noise=GradientDither.smoothNoise(x,y,34);
            if(!Double.isFinite(noise)||noise<0||noise>1)throw new AssertionError("Noise outside range");
        }
        // Even with strong edge softness the beginning/end always stay stable.
        for(int i=0;i<100;i++) {
            if(GradientDither.indexAtProgress(0.0,weights,100,i,12,44)!=0)
                throw new AssertionError("First step changed");
            if(GradientDither.indexAtProgress(1.0,weights,100,i,12,44)!=3)
                throw new AssertionError("Last step changed");
        }
        System.out.println("GradientSpatialBlendTest OK");
    }
}
