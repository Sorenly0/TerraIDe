import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Random;
import java.util.function.LongSupplier;
import ru.gravityforest.terrainmorph.core.*;

/** Optional JDK 25 microbenchmark. Run separately from the correctness suite.
 * Use one worker to account for every allocation on the measured thread.
 * After python tests/run_core_tests.py:
 * java -cp build/core-tests tests/BrushPerformanceBenchmark.java
 */
public final class BrushPerformanceBenchmark {
    private static volatile long sink;
    private static final com.sun.management.ThreadMXBean METER =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    private static void run(String name, int count, LongSupplier work) {
        long[] times=new long[7], bytes=new long[7];
        for(int pass=-4;pass<times.length;pass++) {
            long sum=0;
            long allocated=METER.getCurrentThreadAllocatedBytes();
            long start=System.nanoTime();
            for(int i=0;i<count;i++)sum+=work.getAsLong();
            long ns=System.nanoTime()-start;
            long used=METER.getCurrentThreadAllocatedBytes()-allocated;
            sink=sum;
            if(pass>=0) {
                times[pass]=ns/count;
                bytes[pass]=used/count;
            }
        }
        Arrays.sort(times);
        Arrays.sort(bytes);
        System.out.printf(java.util.Locale.ROOT,"%s %.2f us %d B checksum %d%n",
                name,times[3]/1000.0,bytes[3],sink);
    }

    private static long stroke(boolean vertical) {
        var preview=new BrushStrokeSilhouette();
        long sum=0;
        for(int i=0;i<2000;i++){
            preview.append(vertical?0:i,64,vertical?i:0,1,1,false,"circle",16,16);
            if(i%40==39)sum+=preview.outline().size();
        }
        return sum+preview.tileCount();
    }

    public static void main(String[] args) {
        System.setProperty("terraide.compute.workers","1");
        int side=33;
        int[][] colors=new int[side][side],heights=new int[side][side];
        String[][] families=new String[side][side];
        var random=new Random(118);
        int[] palette=random.ints(24,0,1<<24).toArray();
        for(int y=0;y<side;y++)for(int x=0;x<side;x++){
            colors[y][x]=random.nextInt(8)==0?-1:palette[random.nextInt(palette.length)];
            families[y][x]=random.nextInt(5)==0?"soil":"rock";
        }
        var grid=new RgbFilter.Grid(colors,heights);
        for(var op:new RgbFilter.Operation[]{RgbFilter.Operation.MEAN,RgbFilter.Operation.GAUSSIAN,
                RgbFilter.Operation.OPEN,RgbFilter.Operation.BRIGHTEN}) {
            for(boolean square:new boolean[]{false,true}) {
                run(op+(square?" box":" disc"),90,
                        ()->Arrays.deepHashCode(RgbFilter.apply(grid,op,3,80,2,square)));
                if(op==RgbFilter.Operation.BRIGHTEN)break;
            }
        }
        for(var mode:new TonalNeighborhood.Mode[]{TonalNeighborhood.Mode.MEDIAN,TonalNeighborhood.Mode.OPEN})
            run("Tonal "+mode,45,()->Arrays.deepHashCode(TonalNeighborhood.apply(grid,families,mode,2,2,80,false)));
        run("Stroke X",4,()->stroke(false));
        run("Stroke Z",2,()->stroke(true));
    }
}
