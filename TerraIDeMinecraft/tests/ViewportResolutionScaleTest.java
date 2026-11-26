import ru.gravityforest.terrainmorph.client.EditorViewport;
import ru.gravityforest.terrainmorph.client.EditorViewportResolution;

public final class ViewportResolutionScaleTest {
    public static void main(String[] args) {
        int checks = 0;
        for (int guiWidth = 640; guiWidth <= 2560; guiWidth += 79) {
            for (int guiHeight = 480; guiHeight <= 1440; guiHeight += 61) {
                EditorViewport.PixelArea area = EditorViewport.pixelArea(
                        guiWidth, guiHeight, guiWidth, guiHeight);
                float scale = 1.0f;
                for (int k=0; k<3; k++) {
                    int w = EditorViewportResolution.scaled(area.width(),scale);
                    int h = EditorViewportResolution.scaled(area.height(),scale);
                    if (w > area.width() || h > area.height()) {
                        throw new AssertionError("Backbuffer larger than editor pane");
                    }
                    if (w < 64 || h < 64) throw new AssertionError("Too small backbuffer");
                    checks++;
                    scale = EditorViewportResolution.nextScale(scale);
                }
                if (scale != 1.0f) throw new AssertionError("Scale cycle must return to 100%");
            }
        }
        if (EditorViewportResolution.scaled(1459, 1.0f) != 1459
                || EditorViewportResolution.scaled(1459, 0.75f) != 1094
                || EditorViewportResolution.scaled(1459, 0.5f) != 730) {
            throw new AssertionError("Incorrect reference viewport sizes");
        }
        System.out.println("PASS: " + checks + " independent GPU backing resolution checks");
    }
}
