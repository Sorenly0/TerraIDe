import ru.gravityforest.terrainmorph.core.BrushLayerStencil;
import ru.gravityforest.terrainmorph.core.LayerCapturePlan;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

public final class LayerCapturePlanTest {
    private static String key(int x, int y, int z) {return x+":"+y+":"+z;}
    private static int[] map(int ax,int ay,int az,int n,int axis,int sign,int u,int v) {
        return switch(axis) {
            case 0 -> new int[] {ax+n*sign,ay+v,az+u};
            case 1 -> new int[] {ax+u,ay+n*sign,az+v};
            case 2 -> new int[] {ax+u,ay+v,az+n*sign};
            default -> throw new AssertionError();
        };
    }
    private static void check(boolean b,String message) {
        if(!b)throw new AssertionError(message);
    }
    public static void main(String[] args) {
        Random random=new Random(202611100754L);
        LayerCapturePlan plan=new LayerCapturePlan();
        String[] shapes={"circle","oval","square","rectangle","diamond"};
        int sparse=0, skipped=0, dense=0;
        long checked=0;
        for(int trial=0;trial<22000;trial++) {
            int radius=1+random.nextInt(16);
            String shape=shapes[random.nextInt(shapes.length)];
            int second=1+random.nextInt(16);
            int normal=random.nextInt(radius*2+1)-radius;
            BrushLayerStencil.Layer layer=BrushLayerStencil.cached(shape,radius,second).layer(normal);
            int[] uv=layer.packedUv(); int halo=layer.halo();
            if(halo<0||uv.length==0)continue;
            int axis=random.nextInt(3),sign=random.nextBoolean()?1:-1;
            int ax=random.nextInt(12000)-6000,ay=random.nextInt(240)-72,az=random.nextInt(12000)-6000;
            int minY=random.nextBoolean()?-64:random.nextInt(220)-64;
            int maxY=random.nextBoolean()?319:random.nextInt(220)+minY;
            int influence=random.nextInt(5)==0 ? -1 : random.nextInt(10);
            boolean preserve=random.nextBoolean();
            Set<String> visited=new HashSet<>();
            double fraction=switch(random.nextInt(7)) {
                case 0 -> 0.0;
                case 1 -> 1.0;
                case 2 -> 0.5;
                case 3 -> 0.9;
                case 4 -> 0.99;
                case 5 -> 0.2;
                default -> 0.75;
            };
            for(int packed:uv) {
                int[] xyz=map(ax,ay,az,normal,axis,sign,BrushLayerStencil.u(packed),BrushLayerStencil.v(packed));
                if(random.nextDouble()<fraction) visited.add(key(xyz[0],xyz[1],xyz[2]));
            }
            int result=plan.prepare(uv,halo,ax,ay,az,normal,axis,sign,minY,maxY,
                    influence,preserve,(x,y,z)->visited.contains(key(x,y,z)));
            boolean anyFresh=false;
            Set<Integer> expectedFresh=new HashSet<>();
            for(int packed:uv) {
                int u=BrushLayerStencil.u(packed),v=BrushLayerStencil.v(packed);
                int[] xyz=map(ax,ay,az,normal,axis,sign,u,v);
                if(xyz[1]>=minY&&xyz[1]<=maxY&&!visited.contains(key(xyz[0],xyz[1],xyz[2]))) {
                    anyFresh=true;
                    expectedFresh.add(packed);
                }
            }
            check((result==LayerCapturePlan.SKIP)==!anyFresh,"skip mismatch "+trial);
            if(result==LayerCapturePlan.SKIP) {skipped++;continue;}
            if(result==LayerCapturePlan.DENSE) {dense++;continue;}
            sparse++;
            check(plan.compactLength()<=uv.length,"oversized plan");
            Set<Integer> compact=new HashSet<>();
            int oldOrder=-1;
            for(int i=0;i<plan.compactLength();i++) {
                int packed=plan.compactUv()[i];
                compact.add(packed);
                int pos=-1;
                for(int j=0;j<uv.length;j++)if(uv[j]==packed){pos=j;break;}
                check(pos>oldOrder,"compaction order changed");
                oldOrder=pos;
            }
            for(int packed:uv) {
                int u=BrushLayerStencil.u(packed),v=BrushLayerStencil.v(packed);
                boolean fresh=expectedFresh.contains(packed);
                if(influence==0) {
                    check(compact.contains(packed)==(fresh||preserve&&u==0&&v==0),"pointwise mismatch");
                } else {
                    boolean need=preserve&&u==0&&v==0;
                    for(int f:expectedFresh) {
                        if(Math.abs(BrushLayerStencil.u(f)-u)<=influence
                                && Math.abs(BrushLayerStencil.v(f)-v)<=influence) {need=true;break;}
                    }
                    check(compact.contains(packed)==need,"halo mismatch "+trial);
                }
                if(compact.contains(packed)) check(plan.isFresh(u,v,halo)==fresh,"fresh mismatch");
                checked++;
            }
        }
        // Reuse across changing dimensions, including previously touched cells.
        int[] small={0};
        Set<String> visited=Set.of(key(-10,-10,-10));
        check(plan.prepare(small,0,-10,-10,-10,0,1,1,-64,319,0,true,
                (x,y,z)->visited.contains(key(x,y,z)))==LayerCapturePlan.SKIP,"clear/single");
        check(plan.prepare(small,0,-10,-10,-10,0,1,1,-64,319,0,true,(x,y,z)->false)
                ==LayerCapturePlan.SPARSE,"reuse after skip");
        check(plan.isFresh(0,0,0),"stale visited bit");
        System.out.println("LayerCapturePlanTest passed: " + sparse+" sparse, "+skipped+
                " skipped, "+dense+" dense, "+checked+" expected halo cells");
    }
}
