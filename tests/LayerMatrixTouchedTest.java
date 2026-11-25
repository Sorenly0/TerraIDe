import ru.gravityforest.terrainmorph.core.LayerMatrixCache;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;

/** Fuzz full clearing against touched-cell clearing across size/mode changes. */
public final class LayerMatrixTouchedTest {
    private static void compare(LayerMatrixCache a,LayerMatrixCache b,int trial) {
        if (!Arrays.deepEquals(a.rgb(),b.rgb()))throw new AssertionError("rgb "+trial);
        if (!Arrays.deepEquals(a.samples(),b.samples()))throw new AssertionError("sample "+trial);
        if (!Arrays.deepEquals(a.heights(),b.heights()))throw new AssertionError("heights "+trial);
    }
    public static void main(String[] args) {
        LayerMatrixCache baseline=new LayerMatrixCache(), fast=new LayerMatrixCache();
        Random random=new Random(2026111054L);
        int prevSide=0,prevCount=0;
        int[] touched=new int[0];
        long checked=0;
        for (int trial=0;trial<45000;trial++) {
            int side=trial%31==0 ? 1+random.nextInt(38) : prevSide;
            boolean separate=trial%107==0 ? random.nextBoolean() : trial%2==0;
            baseline.prepare(side,separate);
            fast.prepareTouched(side,separate,touched,prevCount);
            compare(baseline,fast,trial);
            int[] current=new int[side*side];
            boolean[] marked=new boolean[side*side];
            int currentCount=0;
            int count=random.nextInt(side*side+1);
            for(int i=0;i<count;i++) {
                int offset=random.nextInt(side*side);
                if(marked[offset])continue;
                marked[offset]=true;
                current[currentCount++]=offset;
                int y=offset/side,x=offset%side;
                int value=random.nextInt(0x1000000);
                baseline.rgb()[y][x]=fast.rgb()[y][x]=value;
                baseline.heights()[y][x]=fast.heights()[y][x]=random.nextInt(128)-64;
                if(separate)baseline.samples()[y][x]=fast.samples()[y][x]=random.nextInt(0x1000000);
            }
            touched=current;
            prevCount=currentCount;
            prevSide=side;
            checked+=side*side;
        }
        System.out.println("LayerMatrixTouchedTest passed: "+checked+" matrix cells, 45000 reused layers");
    }
}
