import java.util.*;
import java.util.concurrent.*;
import ru.gravityforest.terrainmorph.core.*;

public final class ParallelFilterParityTest {
    private static void check(boolean value,String reason) {if(!value)throw new AssertionError(reason);}
    public static void main(String[] args) throws Exception {
        System.setProperty("terraide.compute.workers","3");
        check(FilterComputePool.workers()==3,"explicit worker count");
        var arrived=new CountDownLatch(2);
        var workerThreads=ConcurrentHashMap.<Thread>newKeySet();
        FilterComputePool.rows(33,2000,true,(from,to)->{
            workerThreads.add(Thread.currentThread());
            arrived.countDown();
            try {check(arrived.await(5,TimeUnit.SECONDS),"workers did not run concurrently");}
            catch(InterruptedException e){throw new RuntimeException(e);}
        });
        check(workerThreads.size()>=2,"must use multiple worker threads");
        Random random=new Random(767);
        long checks=0;
        for(int round=0;round<160;round++) {
            int h=24+random.nextInt(16),w=24+random.nextInt(16);
            int[][] rgb=new int[h][w],heights=new int[h][w];
            String[][] families=new String[h][w];
            boolean[][] targets=new boolean[h][w];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                rgb[y][x]=random.nextInt(7)==0?-1:random.nextInt(1<<24);
                heights[y][x]=random.nextInt(9);
                families[y][x]=random.nextBoolean()?"rock":"soil";
                targets[y][x]=true;
            }
            var grid=new RgbFilter.Grid(rgb,heights);
            int[][] original=RgbFilter.copy(rgb);
            int radius=1+random.nextInt(3),slope=random.nextInt(9),strength=random.nextInt(101);
            boolean square=random.nextBoolean();
            for(var op:RgbFilter.Operation.values()){
                int[][] serial=RgbFilter.applySequential(grid,op,radius,strength,slope,square);
                int[][] parallel=RgbFilter.apply(grid,op,radius,strength,slope,square);
                int[][] sparse=RgbFilter.applySelected(grid,op,radius,strength,slope,square,targets);
                check(Arrays.deepEquals(serial,parallel),"RGB serial/parallel "+op);
                check(Arrays.deepEquals(serial,sparse),"RGB dense/sparse "+op);
                checks+=(long)h*w;
            }
            for(var mode:TonalNeighborhood.Mode.values()){
                int[][] serial=TonalNeighborhood.applySequential(grid,families,mode,radius,slope,strength,square);
                int[][] parallel=TonalNeighborhood.apply(grid,families,mode,radius,slope,strength,square);
                check(Arrays.deepEquals(serial,parallel),"tonal serial/parallel "+mode);
                checks+=(long)h*w;
            }
            check(Arrays.deepEquals(original,rgb),"input mutated");
        }
        System.out.println("ParallelFilterParityTest OK: "+checks+" cell comparisons; "+workerThreads.stream().map(Thread::getName).sorted().toList());
    }
}
