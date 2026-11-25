import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import ru.gravityforest.terrainmorph.core.BrushLayerStencil;
import ru.gravityforest.terrainmorph.core.LayerPaintCoverage;

public final class LayerPaintCoverageTest {
    private static String key(int x,int y,int z) {return x+":"+y+":"+z;}
    private static int[] map(int x,int y,int z,int n,int axis,int sign,int u,int v) {
        return switch(axis) {
            case 0 -> new int[] {x+n*sign,y+v,z+u};
            case 1 -> new int[] {x+u,y+n*sign,z+v};
            case 2 -> new int[] {x+u,y+v,z+n*sign};
            default -> throw new AssertionError();
        };
    }
    private static int pack(int u,int v) {return (u<<16)|(v&0xffff);}
    public static void main(String[] args) {
        Random r=new Random(20261110L);
        long checks=0;
        for(int trial=0;trial<20000;trial++) {
            int count=1+r.nextInt(140), ax=r.nextInt(800)-400,ay=r.nextInt(320)-160,az=r.nextInt(800)-400;
            int n=r.nextInt(33)-16,axis=r.nextInt(3),sign=r.nextBoolean()?1:-1;
            int minY=-64,maxY=319;
            int[] uv=new int[count];
            Set<String> seen=new HashSet<>();
            boolean expected=true;
            for(int i=0;i<count;i++) {
                int u=r.nextInt(33)-16,v=r.nextInt(33)-16;
                uv[i]=pack(u,v);
                int[] xyz=map(ax,ay,az,n,axis,sign,u,v);
                if(xyz[1]>=minY&&xyz[1]<=maxY && r.nextInt(100)<70)
                    seen.add(key(xyz[0],xyz[1],xyz[2]));
            }
            for(int packed:uv) {
                int[] xyz=map(ax,ay,az,n,axis,sign,BrushLayerStencil.u(packed),BrushLayerStencil.v(packed));
                if(xyz[1]>=minY && xyz[1]<=maxY&&!seen.contains(key(xyz[0],xyz[1],xyz[2])))expected=false;
            }
            boolean actual=LayerPaintCoverage.fullyCovered(uv,ax,ay,az,n,axis,sign,minY,maxY,
                    (x,y,z)->seen.contains(key(x,y,z)));
            if(actual!=expected)throw new AssertionError("trial "+trial);
            checks++;
        }
        int[] uv={pack(-12,-20),pack(0,0),pack(14,9)};
        Set<String> all=new HashSet<>();
        for(int axis=0;axis<3;axis++)for(int sign:new int[]{-1,1})for(int packed:uv) {
            int[] xyz=map(-100,-60,83,15,axis,sign,BrushLayerStencil.u(packed),BrushLayerStencil.v(packed));
            all.add(key(xyz[0],xyz[1],xyz[2]));
        }
        for(int axis=0;axis<3;axis++)for(int sign:new int[]{-1,1}) {
            if(!LayerPaintCoverage.fullyCovered(uv,-100,-60,83,15,axis,sign,-100,319,
                    (x,y,z)->all.contains(key(x,y,z))))throw new AssertionError("fully covered face");
        }
        if(!LayerPaintCoverage.fullyCovered(uv,0,500,0,0,1,1,-64,319,(x,y,z)->false))
            throw new AssertionError("out of world must be irrelevant");
        if(LayerPaintCoverage.fullyCovered(uv,0,40,0,0,1,1,-64,319,(x,y,z)->false))
            throw new AssertionError("unpainted layer must be processed");
        System.out.println("LayerPaintCoverageTest passed: "+checks+" randomized layers");
    }
}
