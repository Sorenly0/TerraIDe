import java.util.*;
import ru.gravityforest.terrainmorph.core.*;

public final class SingleBrushLayerPlanTest {
    static void check(boolean value, String msg) { if (!value) throw new AssertionError(msg); }
    public static void main(String[] args) {
        Random random = new Random(64031);
        SectionVoxelVisitSet visited = new SectionVoxelVisitSet();
        SingleBrushLayerPlan plan = new SingleBrushLayerPlan();
        long compared=0; int sparse=0, skipped=0, dense=0;
        for (int trial=0; trial<3500; trial++) {
            if (trial%25==0) visited.clear();
            int ax=random.nextInt(60)-30, ay=random.nextInt(35)-20, az=random.nextInt(60)-30;
            int radius=3+random.nextInt(16), axis=random.nextInt(3), normal=random.nextInt(2*radius+1)-radius;
            int sign=random.nextBoolean()?1:-1;
            String shape = new String[]{"circle","square","oval","rectangle","diamond"}[trial%5];
            // Fixed small set of radii avoids generating excessive test stencils.
            BrushLayerStencil.Layer layer = BrushLayerStencil.cached(shape,radius,Math.max(1,radius/2)).layer(normal);
            int lo=ay-random.nextInt(20),hi=ay+random.nextInt(20);
            int[] fresh = new int[layer.size()]; int count=0;
            int density = trial%4==0 ? 100 : trial%4==1 ? 85 : trial%4==2 ? 20 : 0;
            for(int packed:layer.packedUv()) {
                int u=packed>>16,v=(short)packed;
                int x=ax+(axis==0?normal*sign:u),y=ay+(axis==1?normal*sign:v),z=az+(axis==2?normal*sign:axis==0?u:v);
                if(random.nextInt(100)<density)visited.add(x,y,z);
            }
            for(int packed:layer.packedUv()) {
                int u=packed>>16,v=(short)packed;
                int x=ax+(axis==0?normal*sign:u),y=ay+(axis==1?normal*sign:v),z=az+(axis==2?normal*sign:axis==0?u:v);
                if(y>=lo&&y<=hi&&!visited.contains(x,y,z))fresh[count++]=packed;
            }
            int prior=visited.size();
            int n=plan.prepare(layer,visited,ax,ay,az,normal,axis,sign,lo,hi,1_600_000);
            check(visited.size()==prior,"planning mutated visited");
            if(n>=0){check(n==count,"count "+trial);for(int i=0;i<n;i++)check(fresh[i]==plan.offsets()[i],"order "+trial);sparse++;if(n==0)skipped++;compared+=n;}
            else dense++;
            // A cap clear inside the scan invalidates preflight assumptions.
            check(plan.prepare(layer,visited,ax,ay,az,normal,axis,sign,lo,hi,prior)==SingleBrushLayerPlan.DENSE,"cap fallback");
            for(int k=0;k<4;k++){
                int x=ax+random.nextInt(32)-16,y=ay,z=az+random.nextInt(32)-16;
                int len=random.nextInt(64); boolean alongZ=random.nextBoolean();
                long expected=0;
                for(int i=0;i<len;i++)if(visited.contains(x+(alongZ?0:i),y,z+(alongZ?i:0)))expected|=1L<<i;
                check(expected==visited.visitedRowBits(x,y,z,len,alongZ),"row parity "+trial);
            }
        }
        // Specifically check sparse (not promoted) sections and boundary offsets.
        visited.clear();
        for(int i=0;i<5;i++)visited.add(-17+i,-64,-16);
        check(visited.visitedRowBits(-20,-64,-16,20,false)==(31L<<3),"sparse x");
        visited.clear();
        for(int i=0;i<5;i++)visited.add(-16,-64,-17+i);
        check(visited.visitedRowBits(-16,-64,-20,20,true)==(31L<<3),"sparse z");
        check(sparse>500&&dense>500&&skipped>100,"coverage");
        System.out.println("SingleBrushLayerPlanTest OK: "+sparse+" sparse, "+skipped+" fully covered, "+dense+" dense; "+compared+" ordered fresh positions; 14000 random rows");
    }
}
