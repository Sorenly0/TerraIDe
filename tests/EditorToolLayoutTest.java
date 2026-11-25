import ru.gravityforest.terrainmorph.client.EditorToolLayout;

public final class EditorToolLayoutTest {
    public static void main(String[] args) {
        if (EditorToolLayout.shapeY("single_brush",false,false)!=79)
            throw new AssertionError("Ordinary brush must keep its recent blocks row");
        if (EditorToolLayout.shapeY("gradient_brush",false,false)!=41
                || EditorToolLayout.parametersY("gradient_brush",false,false)!=76)
            throw new AssertionError("Gradient needs its saved vertical room for palette stops");
        if (EditorToolLayout.shapeY("rgb_gaussian",false,false)!=41
                || EditorToolLayout.parametersY("saturation",false,false)!=76)
            throw new AssertionError("Auto filters must not reserve blank space for a block chooser");
        if (EditorToolLayout.NATURE_MATERIAL_ROW_Y+19 >= EditorToolLayout.NATURE_LOOK_ROW_Y
                || EditorToolLayout.NATURE_LOOK_ROW_Y+18 >= EditorToolLayout.shapeY("nature_forest",false,true))
            throw new AssertionError("Nature material, look and shape controls overlap");
        if (EditorToolLayout.shapeY("nature_cliff",false,true)!=87
                || EditorToolLayout.parametersY("nature_forest",false,true)!=122)
            throw new AssertionError("Nature should reserve two separate rows for materials and painting look");
        if (EditorToolLayout.parametersY("biome_brush",true,false)!=119)
            throw new AssertionError("Biome picker must not overlap the general slider heading");
        if (EditorToolLayout.commonSliderCount("single_brush","Кисти","circle")!=3
                || EditorToolLayout.commonSliderCount("gradient_brush","Кисти","circle")!=3
                || EditorToolLayout.commonSliderCount("tonal_dark","Тон","circle")!=2
                || EditorToolLayout.commonSliderCount("rgb_gaussian","Сглаживание","circle")!=3
                || EditorToolLayout.commonSliderCount("nature_moss","Природа","circle")!=3
                || EditorToolLayout.commonSliderCount("biome_brush","Природа","circle")!=2)
            throw new AssertionError("Tool-specific slider divider overlaps a common slider");
        if (EditorToolLayout.commonSliderCount("rgb_gaussian","Сглаживание","oval")!=4)
            throw new AssertionError("Second brush radius belongs to the common slider area");
        System.out.println("PASS compact per-tool vertical layouts");
    }
}
