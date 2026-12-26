import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import ru.gravityforest.terrainmorph.core.*;
public final class PreviewRasterAndWaterTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static int[][] expand(GradientPreviewRaster.Raster raster){
        int[][] output=new int[raster.rows()][raster.columns()];
        for(var run:raster.runs())Arrays.fill(output[run.row()],run.from(),run.to(),run.color());
        return output;
    }
    public static void main(String[] args){
        Random random=new Random(773);
        long cells=0,runs=0;
        for(int trial=0;trial<300;trial++){
            int size=1+random.nextInt(12),width=1+random.nextInt(250),height=1+random.nextInt(20),blend=random.nextInt(101);
            var ids=new ArrayList<String>();var weights=new ArrayList<Integer>();
            for(int i=0;i<size;i++){ids.add(""+i);weights.add(random.nextInt(101));}
            var cache=new GradientPreviewRaster();
            AtomicInteger calls=new AtomicInteger();
            java.util.function.ToIntFunction<String> resolver=id->{calls.incrementAndGet();return Integer.parseInt(id);};
            var raster=cache.transition(ids,weights,blend,1,width,height,resolver);
            int[][] actual=expand(raster);
            List<Integer> normalized=GradientWeights.normalize(ids,weights);
            int[] bands=GradientPreviewBands.indices(normalized,raster.columns());
            for(int y=0;y<raster.rows();y++)for(int x=0;x<raster.columns();x++){
                int base=bands[x],mixed=GradientDither.indexAtProgress((x+0.5)/(double)raster.columns(),normalized,blend,x*2,y*2,0);
                check(actual[y][x]==(0xFF000000|(Math.abs(mixed-base)<=1?mixed:base)),"transition parity");
            }
            var ribbon=cache.ribbon(ids,weights,blend,1,width,resolver);
            int[][] line=expand(ribbon);
            for(int x=0;x<ribbon.columns();x++)check(line[0][x]==(0xFF000000|GradientDither.indexAtProgress((x*2+0.5)/(double)width,weights,blend,x*6,0,0)),"ribbon parity");
            check(cache.transition(ids,weights,blend,1,width,height,resolver)==raster && calls.get()==size,"steady frame cache");
            check(cache.ribbon(ids,weights,blend,1,width,resolver)==ribbon,"ribbon cache");
            cache.transition(ids,weights,blend,2,width,height,resolver);
            check(calls.get()==2*size,"resource revision invalidation");
            cells+=(long)raster.columns()*raster.rows()+ribbon.columns();
            runs+=raster.runs().size()+ribbon.runs().size();
        }
        long checked=0;
        for(int trial=0;trial<10000;trial++){
            boolean[][] water=new boolean[9][9];
            for(int x=0;x<9;x++)for(int z=0;z<9;z++)water[x][z]=random.nextInt(13)==0;
            double expected=0;
            for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)if(x*x+z*z<=16&&water[x+4][z+4])expected=Math.max(expected,1-Math.sqrt(x*x+z*z)/5);
            int[] reads={0};
            double result=RadialWaterSearch.nearest((x,z)->{reads[0]++;return water[x+4][z+4];});
            check(Double.doubleToLongBits(expected)==Double.doubleToLongBits(result),"water parity");
            checked+=reads[0];
        }
        int[] reads={0};check(RadialWaterSearch.nearest((x,z)->{reads[0]++;return x==0&&z==0;})==1&&reads[0]==1,"center water");
        int[] probes={0};
        var dry=new RadialWaterSearch.Preview((x,y,z)->{probes[0]++;return false;});
        for(int z=-3;z<=3;z++)for(int x=-3;x<=3;x++)
            check(dry.nearest(x,64,z)==0,"dry preview");
        check(probes[0]<=15*15,"overlapping columns were reread");
        System.out.println("Dry 7x7 preview: "+probes[0]+" column probes instead of "+49*49);
        int[] level={63};
        var shoreline=new RadialWaterSearch.Preview((x,y,z)->x==2 && z==2
                && y-2<=level[0] && level[0]<=y+1);
        check(shoreline.nearest(2,64,2)==1 && shoreline.nearest(2,67,2)==0,"height alias");
        shoreline.reset();
        check(shoreline.nearest(2,67,2)==0 && shoreline.nearest(2,64,2)==1,"reverse order");
        level[0]=67;
        shoreline.reset();
        check(shoreline.nearest(2,64,2)==0 && shoreline.nearest(2,67,2)==1,"stale layer");
        RadialWaterSearch.Probe water=(x,y,z)->Math.floorMod(x*101+y*11+z*79,37)==0;
        var preview=new RadialWaterSearch.Preview(water);
        for(int i=0;i<10000;i++){
            int x=random.nextInt(7)-3+(i%3)*16, z=random.nextInt(7)-3-(i%2)*16;
            int y=random.nextInt(5)-2;
            double expected=RadialWaterSearch.nearest((dx,dz)->water.hasWater(x+dx,y,z+dz));
            check(expected==preview.nearest(x,y,z),"column collision or stale height");
        }
        System.out.println("PreviewRasterAndWaterTest OK: "+cells+" cells -> "+runs+" runs; water columns "+checked+" / 490000");
    }
}
