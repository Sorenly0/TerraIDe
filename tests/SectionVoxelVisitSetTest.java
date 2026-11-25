import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import ru.gravityforest.terrainmorph.core.SectionVoxelVisitSet;

/** Exact comparisons to packed Minecraft positions through dense and sparse use. */
public final class SectionVoxelVisitSetTest {
    private static long pack(int x,int y,int z) {
        return (((long)x & 0x3ffffffL) << 38)
                | (((long)z & 0x3ffffffL) << 12)
                | ((long)y & 0xfffL);
    }
    private static void check(SectionVoxelVisitSet set,Set<Long> reference,int x,int y,int z) {
        long key=pack(x,y,z);
        assert set.contains(x,y,z)==reference.contains(key)
                : "contains differs at "+x+","+y+","+z;
        boolean expected=reference.add(key);
        assert set.add(x,y,z)==expected
                : "add differs at "+x+","+y+","+z;
        assert set.contains(x,y,z);
        assert set.size()==reference.size();
    }
    public static void main(String[] args) {
        SectionVoxelVisitSet set=new SectionVoxelVisitSet();
        Set<Long> reference=new HashSet<>();
        Random random=new Random(0x5300753L);
        // Dense real-world painting: all local 16x16x16 coordinates, negative
        // section boundaries, then revisit in a different insertion order.
        for(int s=0;s<15;s++) {
            int sx=(s-7)*16, sz=(s%5-2)*16;
            for(int y=-64;y<-48;y++)for(int z=sz;z<sz+16;z++)for(int x=sx;x<sx+16;x++)
                check(set,reference,x,y,z);
        }
        for(int i=0;i<60_000;i++) {
            int s=random.nextInt(15);
            int sx=(s-7)*16;
            int sz=(s%5-2)*16;
            check(set,reference,sx+random.nextInt(16),-64+random.nextInt(16),sz+random.nextInt(16));
        }
        assert set.sectionCount()==15;
        set.clear(); reference.clear();
        assert set.size()==0 && set.sectionCount()==0;
        // Widely separated sparse points exercise map rehash and short-list mode.
        for(int i=0;i<125_000;i++) {
            int x=random.nextInt(60_000_001)-30_000_000;
            int y=random.nextInt(385)-64;
            int z=random.nextInt(60_000_001)-30_000_000;
            check(set,reference,x,y,z);
            if((i%13)==0)check(set,reference,x,y,z);
        }
        assert set.sectionCount()>100_000;
        set.clear(); reference.clear();
        // Cross word boundaries within each section and test the zero key.
        for(int x=-17;x<=17;x++)for(int y=-17;y<=17;y++)for(int z=-17;z<=17;z++) {
            check(set,reference,x,y,z);
        }
        assert set.contains(0,0,0);
        assert !set.contains(18,0,0);
        // Clear after a large table must release all old entries.
        set.clear(); reference.clear();
        check(set,reference,-1,-64,-1);
        check(set,reference,0,0,0);
        check(set,reference,30_000_000,320,-30_000_000);
        System.out.println("SectionVoxelVisitSetTest passed");
    }
}
