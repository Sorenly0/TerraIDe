import ru.gravityforest.terrainmorph.client.EditorSliderLayout;

public final class EditorSliderLayoutTest {
    public static void main(String[] args) {
        if(EditorSliderLayout.BAR_OFFSET<10)throw new AssertionError("Slider track covers font descenders");
        if(EditorSliderLayout.BAR_OFFSET+5>=EditorSliderLayout.ROW_HEIGHT)
            throw new AssertionError("Slider handle collides with the next row");
        for(int row=0;row<48;row++) {
            int y=112+row*EditorSliderLayout.ROW_HEIGHT;
            if(!EditorSliderLayout.hits(y,y+EditorSliderLayout.BAR_OFFSET))
                throw new AssertionError("Track is not clickable: "+row);
            if(EditorSliderLayout.hits(y,y+EditorSliderLayout.ROW_HEIGHT))
                throw new AssertionError("Click leaks into next row: "+row);
        }
        System.out.println("EditorSliderLayoutTest OK");
    }
}
