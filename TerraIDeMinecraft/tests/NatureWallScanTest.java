import java.util.Random;
import ru.gravityforest.terrainmorph.core.NatureWallScan;

public final class NatureWallScanTest {
    private static int oldOffset[][][] = {
        {{0,1,0},{0,-1,0},{0,0,-1},{0,0,1}},
        {{0,1,0},{0,-1,0},{1,0,0},{-1,0,0}}
    };
    private static double reference(int cx,int cy,int cz,int fx,int fz,int bottom,int top,NatureWallScan.Probe probe) {
        double sum=0;
        int count=0;
        int[][] tangents=oldOffset[fx!=0?0:1];
        for(int[] along:tangents) {
            int referenceX=cx+along[0]*2;
            int referenceY=cy+along[1]*2;
            int referenceZ=cz+along[2]*2;
            for(int n=3;n>=-3;n--) {
                int x=referenceX+fx*n,y=referenceY,z=referenceZ+fz*n;
                int ox=x+fx,oy=y,oz=z+fz;
                if(y<bottom || y>top || oy<bottom || oy>top)continue;
                if(probe.exposedWallPair(x,y,z,ox,oy,oz)) {
                    sum+=n;count++;break;
                }
            }
        }
        return count==0?0.0:Math.clamp((sum/count)/3.0,-1.0,1.0);
    }
    public static void main(String[] args) {
        Random r=new Random(744);
        int checked=0;
        for(int i=0;i<25000;i++) {
            int cx=r.nextInt(500)-250,cy=r.nextInt(370)-50,cz=r.nextInt(500)-250;
            int bottom=-64,top=319;
            int face=i%4;
            int fx=face==0?1:face==1?-1:0;
            int fz=face==2?1:face==3?-1:0;
            long seed=r.nextLong();
            NatureWallScan.Probe probe=(x,y,z,ox,oy,oz)->{
                long hash=(x*73428767L)^(y*912931L)^(z*3812015801L)^(seed);
                return ((hash ^ (hash>>>17))&31L)<4L;
            };
            double old=reference(cx,cy,cz,fx,fz,bottom,top,probe);
            double updated=NatureWallScan.concavity(cx,cy,cz,fx,0,fz,bottom,top,probe);
            if(old!=updated)throw new AssertionError("Difference at "+i+": "+old+" vs "+updated);
            checked++;
        }
        NatureWallScan.Probe always=(x,y,z,ox,oy,oz)->true;
        for(int f=-1;f<=1;f+=2) {
            if(NatureWallScan.concavity(0,-100,0,f,0,0,-64,319,always)!=0.0)
                throw new AssertionError("Outside Y range should skip scans");
        }
        try {
            NatureWallScan.concavity(0,0,0,0,1,0,-64,319,always);
            throw new AssertionError("Unexpected vertical direction acceptance");
        } catch(IllegalArgumentException expected) { }
        System.out.println("NatureWallScanTest OK: "+checked+" deterministic comparisons");
    }
}
