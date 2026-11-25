import java.util.*;
import ru.gravityforest.terrainmorph.core.CoordinateChunkWindow;
public final class CoordinateChunkWindowTest {
    private static long key(int x,int z){return ((long)x<<32)|(z&0xffffffffL);}
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args) {
        Map<Long,Integer> refs=new HashMap<>(); Set<Long> loaded=new HashSet<>();
        int[] acquired={0},released={0},reads={0};
        CoordinateChunkWindow.Access a=new CoordinateChunkWindow.Access(){
            public void acquire(int x,int z){refs.merge(key(x,z),1,Integer::sum);acquired[0]++;}
            public void release(int x,int z){long k=key(x,z);check(refs.containsKey(k),"unbalanced release");refs.compute(k,(q,n)->n==1?null:n-1);released[0]++;}
            public boolean loaded(int x,int z){reads[0]++;return loaded.contains(key(x,z));}
        };
        var b=CoordinateChunkWindow.Bounds.around(-16,-1,16,16,16,1,0,1);
        check(b.minX()==-3 && b.maxX()==0 && b.minZ()==-2 && b.maxZ()==1,"negative coordinates");
        try(var window=new CoordinateChunkWindow(a)) {
            for(int i=0;i<4000;i++) {
                var bounds=CoordinateChunkWindow.Bounds.around(i*4-8000,-17,16,16,1,0,0,1);
                window.prepare(bounds);
                loaded.clear(); window.beginPass();
                check(!window.ready(),"unloaded coordinate must wait");
                int before=reads[0];check(!window.ready()&&reads[0]==before,"no repeated polling in same pass");
                loaded.addAll(refs.keySet());window.beginPass();
                check(window.ready(),"resume same coordinate after load");
                check(window.heldCount()<=16,"bounded memory");
                if(i%37==0)try(var other=new CoordinateChunkWindow(a)) {
                    other.prepare(bounds);check(other.ready(),"overlap ready");
                    check(refs.values().stream().allMatch(n->n==2),"shared lease model");
                }
                check(refs.values().stream().allMatch(n->n==1),"overlap release");
            }
        }
        check(refs.isEmpty()&&acquired[0]==released[0],"all tickets released");
        Random random=new Random(766);
        for(int i=0;i<20000;i++){
            int x=random.nextInt(60000001)-30000000,z=random.nextInt(60000001)-30000000;
            int r=1+random.nextInt(16),v=1+random.nextInt(16),d=1+random.nextInt(16);
            int dir=random.nextInt(6),dx=dir==0?1:dir==1?-1:0,dz=dir==2?1:dir==3?-1:0;
            var bounds=CoordinateChunkWindow.Bounds.around(x,z,r,v,d,dx,dz,8);
            for(int j=0;j<10;j++){
                int xx=x+random.nextInt(2*r+1)-r,zz=z+random.nextInt(2*(dx==0&&dz==0?Math.max(v,r):r)+1)-(dx==0&&dz==0?Math.max(v,r):r);
                int n=random.nextInt(d);xx-=dx*n;zz-=dz*n;
                check(bounds.contains(xx>>4,zz>>4),"destination coverage");
            }
        }
        System.out.println("CoordinateChunkWindowTest OK: 4000 moving windows, 200000 coordinate checks");
    }
}
