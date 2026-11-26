import java.util.Random;
import ru.gravityforest.terrainmorph.core.BrushStrengthGate;

/** v0.7.62: exact parity with the historical per-voxel strength threshold. */
public final class BrushStrengthGateTest {
    private static boolean old(int x,int y,int z,int strength) {
        long hash=(x*73428767L)^(y*912931L)^(z*3812015801L);
        return Math.floorMod(hash,100)<strength;
    }
    public static void main(String[] args) {
        Random random=new Random(625371L);
        int n=0;
        int[] fixed={0,1,10,25,50,75,99,100,101};
        for(int i=0;i<120000;i++) {
            int x=random.nextInt(60000001)-30000000;
            int y=random.nextInt(1100)-320;
            int z=random.nextInt(60000001)-30000000;
            for(int strength:fixed) {
                if(BrushStrengthGate.allows(x,y,z,strength)!=old(x,y,z,strength))
                    throw new AssertionError("strength parity " + x + " " + y + " " + z + " " + strength);
                n++;
            }
        }
        for(int strength=0;strength<=100;strength++)
            for(int y=-64;y<=320;y+=5)
                if(BrushStrengthGate.allows(-30000000,y,30000000,strength)
                        !=old(-30000000,y,30000000,strength)) throw new AssertionError("edge");
        System.out.println("BrushStrengthGateTest PASS; " + n + " random cases");
    }
}
