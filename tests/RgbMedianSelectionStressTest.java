import java.util.Arrays;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.RgbFilter;

/** Median quickselect vs exact original sorting in dense and indexed sparse paths. */
public final class RgbMedianSelectionStressTest {
    private static int expected(int[][] values,int[][] depths,int y,int x,int radius,int slope,boolean square) {
        int[] r=new int[49],g=new int[49],b=new int[49];
        int size=0;
        for(int dy=-radius;dy<=radius;dy++) for(int dx=-radius;dx<=radius;dx++) {
            if(!square && dx*dx+dy*dy>radius*radius)continue;
            int py=y+dy,px=x+dx;
            if(py<0 || px<0 || py>=values.length || px>=values[0].length || values[py][px]<0
                    || Math.abs(depths[py][px]-depths[y][x])>slope) continue;
            int v=values[py][px];
            r[size]=(v>>16)&255;g[size]=(v>>8)&255;b[size]=v&255;size++;
        }
        if(size==0)return values[y][x];
        Arrays.sort(r,0,size);Arrays.sort(g,0,size);Arrays.sort(b,0,size);
        return (r[size/2]<<16)|(g[size/2]<<8)|b[size/2];
    }
    public static void main(String[] args) {
        Random rnd=new Random(76057);
        int cells=0;
        for(int iteration=0;iteration<4000;iteration++) {
            int h=2+rnd.nextInt(17),w=2+rnd.nextInt(17),radius=1+rnd.nextInt(3);
            int[][] colors=new int[h][w],heights=new int[h][w];
            boolean uniform = iteration%3==0;
            int base=rnd.nextInt(1<<24);
            for(int y=0;y<h;y++)for(int x=0;x<w;x++) {
                colors[y][x]=(iteration%9==0 && rnd.nextInt(13)==0)?-1:
                        uniform ? base : iteration%3==1 ? rnd.nextInt(16)*0x010101 : rnd.nextInt(1<<24);
                heights[y][x]=rnd.nextInt(8);
            }
            int slope=rnd.nextInt(9);
            boolean square=rnd.nextBoolean();
            RgbFilter.Grid grid=new RgbFilter.Grid(colors,heights);
            int[][] dense=RgbFilter.apply(grid,RgbFilter.Operation.MEDIAN,radius,100,slope,square);
            int[] offsets=new int[h*w];int count=0;
            int[][] selected=new int[h][w];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++) {
                if(colors[y][x]<0)continue;
                int expected=expected(colors,heights,y,x,radius,slope,square);
                if(dense[y][x]!=expected) throw new AssertionError("dense median changed");
                if(rnd.nextBoolean())offsets[count++]=y*w+x;
                cells++;
            }
            RgbFilter.applySelectedOffsetsInto(grid,RgbFilter.Operation.MEDIAN,radius,100,
                    slope,square,offsets,count,selected,new RgbFilter.SelectedWorkspace());
            for(int k=0;k<count;k++) {
                int y=offsets[k]/w,x=offsets[k]%w;
                if(selected[y][x]!=dense[y][x])throw new AssertionError("indexed median changed");
            }
        }
        System.out.println("RgbMedianSelectionStressTest OK ("+cells+" valid cells)");
    }
}
