import ru.gravityforest.terrainmorph.client.MaskPageLayout;

public final class MaskPageLayoutTest {
    public static void main(String[] args) {
        if(MaskPageLayout.MODE_BUTTON_Y+MaskPageLayout.MODE_BUTTON_HEIGHT+8 > MaskPageLayout.HEIGHT_BUTTON_Y)
            throw new AssertionError("Mode dropdown overlaps the height setting");
        if(MaskPageLayout.HEIGHT_BUTTON_Y+MaskPageLayout.HEIGHT_BUTTON_HEIGHT > MaskPageLayout.LOWER_LABEL_Y)
            throw new AssertionError("Height button overlaps lower Y label");
        if(MaskPageLayout.LOWER_SLIDER_Y < MaskPageLayout.LOWER_SLIDER_HIT_TOP
                || MaskPageLayout.LOWER_SLIDER_Y+5 > MaskPageLayout.LOWER_SLIDER_HIT_BOTTOM)
            throw new AssertionError("Lower slider does not agree with mouse hit box");
        if(MaskPageLayout.UPPER_SLIDER_Y < MaskPageLayout.UPPER_SLIDER_HIT_TOP
                || MaskPageLayout.UPPER_SLIDER_Y+5 > MaskPageLayout.UPPER_SLIDER_HIT_BOTTOM)
            throw new AssertionError("Upper slider does not agree with mouse hit box");
        if(MaskPageLayout.LOWER_SLIDER_HIT_BOTTOM >= MaskPageLayout.UPPER_LABEL_Y)
            throw new AssertionError("Lower slider overlaps upper label");
        if(MaskPageLayout.UPPER_SLIDER_HIT_BOTTOM+8 > MaskPageLayout.selectedListTop(true))
            throw new AssertionError("Slider overlaps selected block list");
        if(MaskPageLayout.HEIGHT_BUTTON_Y+MaskPageLayout.HEIGHT_BUTTON_HEIGHT+8
                > MaskPageLayout.selectedListTop(false))
            throw new AssertionError("List overlaps disabled height checkbox");
        if(MaskPageLayout.selectedListTop(true) != 279 || MaskPageLayout.selectedListTop(false) != 189)
            throw new AssertionError("Mask list must occupy the formerly unused status area");
        if(MaskPageLayout.selectedListVisibleRows(279, 600) != 15)
            throw new AssertionError("Incorrect viewport row count for enabled height mask");
        if(MaskPageLayout.selectedListVisibleRows(189, 600) != 20)
            throw new AssertionError("Incorrect viewport row count for disabled height mask");
        System.out.println("MaskPageLayoutTest OK");
    }
}
