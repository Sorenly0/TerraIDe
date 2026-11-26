import ru.gravityforest.terrainmorph.core.StrokeAnchorDeduper;
import java.util.*;
public final class StrokeAnchorDeduperTest {
    private record Anchor(long position,int face) { }
    private static void eq(boolean actual,boolean expected,String what) {
        if (actual!=expected) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        StrokeAnchorDeduper s = new StrokeAnchorDeduper(1);
        eq(s.add(0L,0),true,"first");
        eq(s.add(0L,0),false,"same face duplicate");
        eq(s.add(0L,1),true,"different face");
        eq(s.add(Long.MIN_VALUE,0),true,"negative bits");
        eq(s.add(Long.MIN_VALUE,5),true,"negative bits distinct face");
        eq(s.add(Long.MAX_VALUE,5),true,"max bits");
        for (int face=0;face<6;face++) eq(s.add(0L,face), face!=0&&face!=1,"face contrast");
        Random random=new Random(71123L);
        StrokeAnchorDeduper fast = new StrokeAnchorDeduper(40000);
        HashSet<Anchor> reference = new HashSet<>();
        for (int i=0;i<40000;i++) {
            long packed = random.nextInt(10000) | ((long)random.nextInt(4096)<<38);
            int face = random.nextInt(6);
            eq(fast.add(packed,face),reference.add(new Anchor(packed,face)),"match "+i);
        }
        if (fast.size()!=reference.size()) throw new AssertionError("count mismatch");
        boolean threw=false;
        try { fast.add(1L,6); } catch(IllegalArgumentException e) {threw=true;}
        if (!threw) throw new AssertionError("invalid face must fail");
        System.out.println("StrokeAnchorDeduperTest passed: " + fast.size() + " unique anchors");
    }
}
