import java.util.Arrays;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;

/** Compare the new sampled-only lightness path with the exact full-grid filter. */
public final class TonalSparseSampleOffsetsTest {
    public static void main(String[] args) {
        Random random = new Random(20261111075701L);
        TonalNeighborhood.SelectedWorkspace old = new TonalNeighborhood.SelectedWorkspace();
        TonalNeighborhood.SelectedWorkspace fast = new TonalNeighborhood.SelectedWorkspace();
        long checked = 0, skipped = 0;
        for (int trial = 0; trial < 1600; trial++) {
            int height=1+random.nextInt(40),width=1+random.nextInt(40);
            int[][] colors=new int[height][width], heights=new int[height][width];
            String[][] families=new String[height][width];
            int[] samples=new int[height*width],targets=new int[height*width];
            int sampleCount=0,targetCount=0;
            for (int y=0;y<height;y++) for (int x=0;x<width;x++) {
                int offset=y*width+x;
                // Empty cells exercise stale-lightness protection across layers.
                if (random.nextInt(7)==0 || trial%7==0 && random.nextInt(20)>0) {
                    colors[y][x]=-1;
                } else {
                    colors[y][x]=random.nextInt(5)==0 ? 0x223344 : random.nextInt(0x1000000);
                    samples[sampleCount++]=offset;
                    if(random.nextInt(8)==0)targets[targetCount++]=offset;
                }
                heights[y][x]=random.nextInt(40)-20;
                families[y][x]=random.nextInt(6)==0?null:"family"+random.nextInt(4);
            }
            int radius=random.nextInt(4), slope=random.nextInt(9), strength=random.nextInt(101);
            boolean square=random.nextBoolean();
            RgbFilter.Grid grid=new RgbFilter.Grid(colors,heights);
            for(TonalNeighborhood.Mode mode:TonalNeighborhood.Mode.values()) {
                int[][] baseline=new int[height][width],optimized=new int[height][width];
                for(int[] row:baseline)Arrays.fill(row,0xDEADBE);
                for(int[] row:optimized)Arrays.fill(row,0xDEADBE);
                TonalNeighborhood.applySelectedOffsetsInto(grid,families,mode,radius,slope,strength,square,
                        targets,targetCount,baseline,old);
                TonalNeighborhood.applySelectedSampleOffsetsInto(grid,families,mode,radius,slope,strength,square,
                        targets,targetCount,samples,sampleCount,optimized,fast);
                if(!Arrays.deepEquals(baseline,optimized)) {
                    for(int y=0;y<height;y++)for(int x=0;x<width;x++)
                        if(baseline[y][x]!=optimized[y][x])throw new AssertionError(
                          "tonal mismatch trial="+trial+" mode="+mode+" pos="+x+","+y+
                          " old="+baseline[y][x]+" new="+optimized[y][x]);
                }
                checked+=targetCount;
                skipped+=height*width-sampleCount;
            }
            // Force interleaved dense refreshes to test the full-to-sparse transition.
            if(trial%13==0) {
                int[][] output=new int[height][width];
                TonalNeighborhood.applySelectedOffsetsInto(grid,families,TonalNeighborhood.Mode.ERODE,
                        1,4,50,false,targets,targetCount,output,fast);
            }
        }
        if(checked<100000||skipped<100000)throw new AssertionError("insufficient coverage");
        System.out.println("TonalSparseSampleOffsetsTest passed: "+checked+" output and "+skipped+" skipped samples");
    }
}
