import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import ru.gravityforest.terrainmorph.core.BrushLayerStencil;
import ru.gravityforest.terrainmorph.core.LayerSamplingPlan;
import ru.gravityforest.terrainmorph.core.LayerSamplingPolicy;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;

/** No Minecraft runtime needed: verifies dependency preservation for six faces. */
public final class LayerSamplingPlanTest {
    private static String key(int x,int y,int z) {return x+","+y+","+z;}
    private static int[] world(int x,int y,int z,int normal,int axis,int sign,int u,int v) {
        return switch (axis) {
            case 0 -> new int[]{x + normal*sign,y + v,z + u};
            case 1 -> new int[]{x + u,y + normal*sign,z + v};
            case 2 -> new int[]{x + u,y + v,z + normal*sign};
            default -> throw new AssertionError();
        };
    }
    private static void check(boolean condition,String message) {
        if (!condition) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        check(LayerSamplingPolicy.influenceRadius("blend_scatter", RgbFilter.Operation.MEAN, 3)==7,
                "Scatter neighborhood is wider than normal RGB filters");
        check(LayerSamplingPolicy.influenceRadius("tonal_close",RgbFilter.Operation.MEAN, 3)==6,
                "Two-stage morphology requires double radius");
        check(LayerSamplingPolicy.influenceRadius("none",RgbFilter.Operation.OPEN,3)==6,
                "Fallback morphology requires double radius");
        check(LayerSamplingPolicy.influenceRadius("temperature",RgbFilter.Operation.GAUSSIAN,3)==0,
                "Independent tool must not inherit unrelated fallback operation");
        check(LayerSamplingPolicy.influenceRadius("gradient_brush",RgbFilter.Operation.MEAN,2)==-1,
                "Gradient must not be pruned");
        check(LayerSamplingPolicy.needsCenter("harmony",-1),"Unset harmony anchor");
        check(!LayerSamplingPolicy.needsCenter("harmony",0x443322),"Explicit anchor");

        Random rnd = new Random(1007251L);
        LayerSamplingPlan planner = new LayerSamplingPlan();
        int plans = 0;
        long compared = 0;
        for (int trial = 0; trial < 2200; trial++) {
            int radius = 5 + rnd.nextInt(11);
            String shape = new String[]{"square","rectangle","circle","oval","diamond"}[rnd.nextInt(5)];
            int secondRadius = 2+rnd.nextInt(radius);
            BrushLayerStencil stencil = BrushLayerStencil.cached(shape,radius,secondRadius);
            int normal=rnd.nextInt(2*radius+1)-radius;
            BrushLayerStencil.Layer layer=stencil.layer(normal);
            if (layer.packedUv().length==0) continue;
            int halo=layer.halo();
            int axis=rnd.nextInt(3),sign=rnd.nextBoolean()?1:-1;
            int ax=rnd.nextInt(100)-50,ay=rnd.nextInt(120)-60,az=rnd.nextInt(100)-50;
            int minY=-32,maxY=64;
            // A sliding stroke: old color samples occupy a mostly covered half
            // of the layer, but a fresh fringe still needs all its neighbors.
            int cut=rnd.nextInt(2*halo+1)-halo;
            Set<String> painted=new HashSet<>();
            for (int packed : layer.packedUv()) {
                int u=BrushLayerStencil.u(packed),v=BrushLayerStencil.v(packed);
                int[] p=world(ax,ay,az,normal,axis,sign,u,v);
                if (u<=cut && rnd.nextInt(5)!=0) painted.add(key(p[0],p[1],p[2]));
            }
            int influence=1+rnd.nextInt(4);
            boolean retainCenter=rnd.nextBoolean();
            boolean used=planner.prepare(layer.packedUv(),halo,ax,ay,az,normal,axis,sign,
                    minY,maxY,influence,retainCenter,(x,y,z)->painted.contains(key(x,y,z)));
            if (!used) continue;
            plans++;
            boolean[][] needed=planner.required();
            for (int packed : layer.packedUv()) {
                int u=BrushLayerStencil.u(packed),v=BrushLayerStencil.v(packed);
                int[] p=world(ax,ay,az,normal,axis,sign,u,v);
                if (p[1]<minY||p[1]>maxY||painted.contains(key(p[0],p[1],p[2])))continue;
                for (int dv=-influence;dv<=influence;dv++)
                    for (int du=-influence;du<=influence;du++) {
                        int px=u+du+halo,py=v+dv+halo;
                        if(px>=0&&px<needed.length&&py>=0&&py<needed.length)
                            check(needed[py][px],"Missing neighbor for new paint target, trial "+trial);
                        compared++;
                    }
            }
            if (retainCenter) check(needed[halo][halo],"Lost center anchor");
        }
        check(plans > 80,"Not enough actual pruned plans: "+plans);

        // Pixel-equivalence, not only geometry: construct a dense snapshot,
        // omit samples forbidden by the plan, and compare only new destinations
        // for ALL RGB filter operations, including two-stage OPEN/CLOSE.
        for (int trial=0;trial<500;trial++) {
            int halo=6;
            int side=2*halo+1;
            int influence=1+rnd.nextInt(3);
            int[][] dense=new int[side][side], heights=new int[side][side];
            boolean[][] valid=new boolean[side][side];
            Set<String> painted=new HashSet<>();
            int[] uv=new int[side*side];
            int count=0;
            for(int y=0;y<side;y++)for(int x=0;x<side;x++) {
                uv[count++]=((x-halo)<<16)|((y-halo)&65535);
                dense[y][x]=rnd.nextInt(9)==0?-1:rnd.nextInt(1<<24);
                heights[y][x]=rnd.nextInt(13)-6;
                valid[y][x]=dense[y][x]>=0;
                if(x<halo+2 && rnd.nextInt(8)!=0)
                    painted.add(key(x-halo,y-halo,0));
            }
            boolean used=planner.prepare(uv,halo,0,0,0,0,2,1,-64,319,
                    influence,false,(x,y,z)->painted.contains(key(x,y,z)));
            if(!used)continue;
            boolean[][] needed=planner.required();
            int[][] sparse=new int[side][side];
            for(int y=0;y<side;y++)for(int x=0;x<side;x++)
                sparse[y][x]=needed[y][x]?dense[y][x]:-1;
            RgbFilter.Grid full=new RgbFilter.Grid(dense,heights);
            RgbFilter.Grid reduced=new RgbFilter.Grid(sparse,heights);
            int slope=rnd.nextInt(9),strength=rnd.nextInt(101);
            boolean square=rnd.nextBoolean();
            for(RgbFilter.Operation op : RgbFilter.Operation.values()) {
                int r=op==RgbFilter.Operation.OPEN||op==RgbFilter.Operation.CLOSE
                        ? Math.max(1,influence/2) : influence;
                if(r* (op==RgbFilter.Operation.OPEN||op==RgbFilter.Operation.CLOSE?2:1)>influence) continue;
                int[][] before=RgbFilter.apply(full,op,r,strength,slope,square);
                int[][] after=RgbFilter.apply(reduced,op,r,strength,slope,square);
                for(int y=0;y<side;y++)for(int x=0;x<side;x++) {
                    if(!valid[y][x]||painted.contains(key(x-halo,y-halo,0)))continue;
                    check(before[y][x]==after[y][x],"RGB mismatch "+op+" trial="+trial+" at "+x+","+y);
                }
            }
            if (trial%4==0) {
                String[][] families=new String[side][side];
                for(int y=0;y<side;y++)for(int x=0;x<side;x++)
                    families[y][x]=rnd.nextBoolean()?"soil":"stone";
                for(TonalNeighborhood.Mode op:TonalNeighborhood.Mode.values()) {
                    int r=op==TonalNeighborhood.Mode.OPEN||op==TonalNeighborhood.Mode.CLOSE
                            ? Math.max(1,influence/2):influence;
                    if(r*(op==TonalNeighborhood.Mode.OPEN||op==TonalNeighborhood.Mode.CLOSE?2:1)>influence)continue;
                    int[][] before=TonalNeighborhood.apply(full,families,op,r,slope,strength,square);
                    int[][] after=TonalNeighborhood.apply(reduced,families,op,r,slope,strength,square);
                    for(int y=0;y<side;y++)for(int x=0;x<side;x++) {
                        if(!valid[y][x]||painted.contains(key(x-halo,y-halo,0)))continue;
                        check(before[y][x]==after[y][x],"Tonal mismatch "+op+" trial="+trial+" at "+x+","+y);
                    }
                }
            }
        }
        System.out.println("LayerSamplingPlanTest passed: "+plans+" pruned plans, "+compared+" dependencies checked");
    }
}
