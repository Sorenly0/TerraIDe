import ru.gravityforest.terrainmorph.client.EditorPalette;

public class EditorPaletteTest {
    private static double component(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static double brightness(int rgb) {
        return 0.2126 * component((rgb >> 16) & 255)
                + 0.7152 * component((rgb >> 8) & 255)
                + 0.0722 * component(rgb & 255);
    }

    private static double contrast(int a, int b) {
        double light = Math.max(brightness(a), brightness(b));
        double dark = Math.min(brightness(a), brightness(b));
        return (light + 0.05) / (dark + 0.05);
    }

    public static void main(String[] args) {
        assert contrast(EditorPalette.TEXT, EditorPalette.PANEL_ALT) >= 7.0 : "Text contrast";
        assert contrast(EditorPalette.MUTED, EditorPalette.PANEL_ALT) >= 4.5 : "Muted contrast";
        assert contrast(EditorPalette.ACCENT, EditorPalette.ACTIVE) >= 4.5 : "Accent contrast";
        assert contrast(EditorPalette.PANEL_ALT, EditorPalette.BACKDROP) > 1.25 : "Panels must separate";
        System.out.println("EditorPaletteTest OK");
    }
}
