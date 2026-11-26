import ru.gravityforest.terrainmorph.core.GridScrollbar;
public final class GridScrollbarTest {
    public static void main(String[] args) {
        for(int items=0;items<=2048;items++)for(int cols=3;cols<=4;cols++)for(int visible=1;visible<=7;visible++){
            int max=Math.max(0,(items+cols-1)/cols-visible);
            var first=GridScrollbar.of(items,cols,visible,visible*49-3,0);
            var last=GridScrollbar.of(items,cols,visible,visible*49-3,max);
            if(first.maxScroll()!=max||first.thumbTop()!=0||last.thumbTop()+last.thumbHeight()!=last.trackHeight())throw new AssertionError("endpoints");
            if(last.scrollAt(-100)!=0||last.scrollAt(10000)!=max)throw new AssertionError("drag bounds");
            if(max==0&&first.thumbHeight()!=first.trackHeight())throw new AssertionError("fit");
            int prev=-1;
            for(int i=0;i<=10;i++){
                int value=first.scrollAt((first.trackHeight()-first.thumbHeight())*i/10.0);
                if(value<prev||value>max)throw new AssertionError("monotonic");
                prev=value;
            }
        }
        System.out.println("GridScrollbarTest OK");
    }
}
