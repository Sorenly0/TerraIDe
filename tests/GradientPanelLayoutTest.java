import ru.gravityforest.terrainmorph.client.GradientPanelLayout;

public final class GradientPanelLayoutTest {
    public static void main(String[] args) {
        // Low-height GUI: even when history is present, the palette is scrollable.
        int top=259+52;
        int bottom=460-53-13-5;
        int visible=GradientPanelLayout.visibleRows(top,bottom,25);
        if(visible<2)throw new AssertionError("The compact palette must show rows: "+visible);
        int max=GradientPanelLayout.maxScroll(24,visible);
        if(max<=0 || GradientPanelLayout.indexAt(top,25,max,top)!=max)
            throw new AssertionError("Last palette entries cannot be reached");
        if(GradientPanelLayout.indexAt(top,25,0,top+24)!=0)
            throw new AssertionError("First row click must select first entry");
        if(GradientPanelLayout.maxScroll(0,visible)!=0 || GradientPanelLayout.maxScroll(2,visible)!=0)
            throw new AssertionError("Empty and short palettes must not scroll");
        for(int count=0;count<=24;count++) {
            int pages=GradientPanelLayout.maxScroll(count,visible);
            if(pages<0 || pages>count)throw new AssertionError("Bad scroll range: "+count);
        }
        System.out.println("GradientPanelLayoutTest: OK");
    }
}
