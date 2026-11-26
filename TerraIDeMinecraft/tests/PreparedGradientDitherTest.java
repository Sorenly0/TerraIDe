import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.GradientDither;

public final class PreparedGradientDitherTest {
    public static void main(String[] args) {
        Random random=new Random(5250025);
        for(int count : new int[]{1,2,3,4,8,24,32,64,96}) {
            for(int sample=0;sample<120;sample++) {
                List<Integer> weights=new ArrayList<>();
                for(int i=0;i<count;i++) weights.add(random.nextInt(5)==0 ? 0 : random.nextInt(101));
                int softness=random.nextInt(101);
                GradientDither.Prepared prepared=GradientDither.prepare(weights,softness);
                double[] edges={0,1,0.5,0.00001,0.99999};
                for(int e=0;e<edges.length+60;e++) {
                    double progress=e<edges.length ? edges[e] : random.nextDouble();
                    int x=random.nextInt(400)-200,y=random.nextInt(300)-150,z=random.nextInt(500)-250;
                    int actual=prepared.index(progress,x,y,z);
                    int old=GradientDither.indexAtProgress(progress,weights,softness,x,y,z);
                    if(actual!=old)throw new AssertionError("Gradient mismatch size="+count
                            +" progress="+progress+" old="+old+" new="+actual
                            +" weights="+weights+" softness="+softness);
                }
            }
        }
        System.out.println("PreparedGradientDitherTest OK");
    }
}
