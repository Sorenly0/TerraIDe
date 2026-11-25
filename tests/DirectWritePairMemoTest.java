import ru.gravityforest.terrainmorph.core.DirectWritePairMemo;

public final class DirectWritePairMemoTest {
    public static void main(String[] args) {
        DirectWritePairMemo<Object> memo=new DirectWritePairMemo<>();
        Object a=new Object(),b=new Object(),c=new Object();
        int[] calls={0};
        if(!memo.allows(a,b,(x,y)->{calls[0]++;return true;}))throw new AssertionError();
        if(!memo.allows(a,b,(x,y)->{calls[0]++;return false;}))throw new AssertionError();
        if(memo.allows(a,c,(x,y)->{calls[0]++;return false;}))throw new AssertionError();
        if(memo.allows(a,c,(x,y)->{calls[0]++;return true;}))throw new AssertionError();
        if(calls[0]!=2 || memo.size()!=2)throw new AssertionError("Cache false or true lost");
        // Identity (not equals): different instances with equal values need separate checks.
        String s1=new String("stone"),s2=new String("stone");
        memo.allows(s1,b,(x,y)->true);
        memo.allows(s2,b,(x,y)->true);
        if(memo.size()!=4)throw new AssertionError("Identity collapsed");
        memo.clear();
        if(memo.size()!=0)throw new AssertionError("Clear failed");
        for(int i=0;i<8000;i++)memo.allows(new Object(),b,(x,y)->true);
        if(memo.size()>4096)throw new AssertionError("Unbounded cache");
        System.out.println("DirectWritePairMemoTest passed");
    }
}
