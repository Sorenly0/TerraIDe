import java.util.Arrays;
import ru.gravityforest.terrainmorph.core.*;
/** CPU-only preflight benchmark. No Minecraft world reads/writes are timed. */
public final class SingleBrushOverlapBenchmark {
    static volatile long sink;
    static long time(BrushLayerStencil.Layer layer,SectionVoxelVisitSet visited,boolean fast,int axis,int iterations) {
        SingleBrushLayerPlan plan=new SingleBrushLayerPlan();long total=0;
        long start=System.nanoTime();
        for(int rep=0;rep<iterations;rep++) {
            int count=fast?plan.prepare(layer,visited,-13,70,-9,0,axis,1,-64,319,1_600_000):-1;
            if(count>=0){total+=count;continue;}
            for(int packed:layer.packedUv()) {
                int u=packed>>16,v=(short)packed;
                int x=-13+(axis==0?0:u),y=70+(axis==1?0:v),z=-9+(axis==2?0:axis==0?u:v);
                if(!visited.contains(x,y,z))total++;
            }
        }
        sink=total;return System.nanoTime()-start;
    }
    public static void main(String[] args) {
        BrushLayerStencil.Layer layer=BrushLayerStencil.cached("square",16,16).layer(0);
        for(int axis:new int[]{0,1,2})for(int fresh:new int[]{0,2,12,33}) {
            SectionVoxelVisitSet visited=new SectionVoxelVisitSet();
            for(int v=-16;v<=16;v++)for(int u=-16;u<=16-fresh;u++)
                visited.add(-13+(axis==0?0:u),70+(axis==1?0:v),-9+(axis==2?0:axis==0?u:v));
            if(fresh==33)visited.add(500,70,500);
            for(int i=0;i<3;i++){time(layer,visited,false,axis,1500);time(layer,visited,true,axis,1500);}
            long[] old=new long[5],now=new long[5];int loops=5000;
            for(int i=0;i<5;i++){old[i]=time(layer,visited,false,axis,loops);long a=sink;now[i]=time(layer,visited,true,axis,loops);if(a!=sink)throw new AssertionError("count");}
            Arrays.sort(old);Arrays.sort(now);
            System.out.printf("axis=%d freshCols=%d old %.3f us new %.3f us ratio %.2fx%n",axis,fresh,old[2]/(loops*1000.0),now[2]/(loops*1000.0),(double)old[2]/now[2]);
        }
    }
}
