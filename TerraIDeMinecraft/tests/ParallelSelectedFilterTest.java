import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import ru.gravityforest.terrainmorph.core.*;

public final class ParallelSelectedFilterTest {
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    public static void main(String[] args) throws Exception {
        System.setProperty("terraide.compute.workers","4");
        Set<Thread> threads=ConcurrentHashMap.newKeySet();
        AtomicIntegerArray visits=new AtomicIntegerArray(512);
        check(FilterComputePool.trySelected(512,100,null,(a,b)->{
            threads.add(Thread.currentThread());
            for(int i=a;i<b;i++)visits.incrementAndGet(i);
            check(!FilterComputePool.trySelected(512,100,null,(x,y)->{throw new AssertionError("nested");}),"nested batch");
        }),"selected dispatch");
        check(threads.size()>=2,"multiple threads");
        for(int i=0;i<512;i++)check(visits.get(i)==1,"disjoint ranges");
        int[] duplicate=new int[512];
        check(!FilterComputePool.trySelected(512,100,duplicate,(a,b)->{}),"duplicate fallback");
        Random rng=new Random(770);
        long comparisons=0;
        for(int round=0;round<80;round++){
            int h=33,w=33;
            int[][] rgb=new int[h][w],height=new int[h][w];
            String[][] families=new String[h][w];
            int[] targets=new int[h*w];int n=0;
            boolean[][] selected=new boolean[h][w];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                rgb[y][x]=rng.nextInt(8)==0?-1:rng.nextInt(1<<24);
                height[y][x]=rng.nextInt(7);
                families[y][x]=rng.nextBoolean()?"rock":"soil";
                if(rng.nextInt(4)!=0 && rgb[y][x]>=0){targets[n++]=y*w+x;selected[y][x]=true;}
            }
            var grid=new RgbFilter.Grid(rgb,height);
            int strength=rng.nextInt(101),slope=rng.nextInt(9);
            for(var op:RgbFilter.Operation.values()){
                int[][] expected=RgbFilter.applySequential(grid,op,3,strength,slope,true);
                int[][] actual=new int[h][w];for(int[] row:actual)Arrays.fill(row,-2);
                RgbFilter.applySelectedOffsetsInto(grid,op,3,strength,slope,true,targets,n,actual,new RgbFilter.SelectedWorkspace());
                for(int y=0;y<h;y++)for(int x=0;x<w;x++)check(actual[y][x]==(selected[y][x]?expected[y][x]:-2),"RGB "+op);
                comparisons+=h*w;
            }
            for(var mode:TonalNeighborhood.Mode.values()){
                int[][] expected=TonalNeighborhood.applySequential(grid,families,mode,3,slope,strength,true);
                int[][] actual=new int[h][w];for(int[] row:actual)Arrays.fill(row,-2);
                TonalNeighborhood.applySelectedOffsetsInto(grid,families,mode,3,slope,strength,true,targets,n,actual,new TonalNeighborhood.SelectedWorkspace());
                for(int y=0;y<h;y++)for(int x=0;x<w;x++)check(actual[y][x]==(selected[y][x]?expected[y][x]:-2),"tonal "+mode);
                comparisons+=h*w;
            }
        }
        System.out.println("ParallelSelectedFilterTest OK: "+comparisons+" comparisons; threads="+threads.size());
    }
}
