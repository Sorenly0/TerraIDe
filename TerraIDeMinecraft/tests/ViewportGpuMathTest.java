import ru.gravityforest.terrainmorph.client.EditorViewport;
import ru.gravityforest.terrainmorph.client.EditorViewportRay;
import ru.gravityforest.terrainmorph.client.EditorViewportTransform;

public final class ViewportGpuMathTest {
    private static int checked;

    private static void verify(boolean condition, String message) {
        checked++;
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        int[][] screens = {
                {2560,1440,2560,1440},
                {1280,720,2560,1440},
                {1920,1080,3840,2160},
                {854,480,854,480},
                {640,480,1280,960},
                {3440,1440,3440,1440}
        };
        for (int[] s : screens) {
            EditorViewport.Area area = EditorViewport.area(s[0],s[1]);
            EditorViewport.PixelArea pixels = EditorViewport.pixelArea(s[0],s[1],s[2],s[3]);
            verify(pixels.width()>0 && pixels.width()<s[2], "GPU viewport width");
            verify(pixels.height()>0 && pixels.height()<s[3], "GPU viewport height");
            // Real OpenGL blit uses end coordinates, not width/height as its
            // destination end. This catches the old black-stripe crop.
            int destX0 = pixels.left();
            int destY0 = s[3] - pixels.bottom();
            int destX1 = destX0 + pixels.width();
            int destY1 = destY0 + pixels.height();
            verify(destX1 - destX0 == pixels.width(), "Exact blit destination width");
            verify(destY1 - destY0 == pixels.height(), "Exact blit destination height");
            verify(destX1 == pixels.right(), "Blit reaches right viewport edge");
            verify(destY1 == s[3] - pixels.top(), "Blit reaches top viewport edge");
            double exact = EditorViewport.physicalAspectCorrection(s[0], s[1], s[2], s[3]);
            double expected = (s[2] / (double) s[3]) / (pixels.width() / (double) pixels.height());
            verify(Math.abs(exact - expected) < 1e-12, "Physical projection correction");
            verify(exact > 0.0 && Double.isFinite(exact), "Finite physical projection");
            EditorViewportTransform.Parameters transform = EditorViewportTransform.forArea(area,s[0],s[1]);
            double fullAspect = (double)s[0] / s[1];
            double viewportAspect = (double)area.width() / area.height();
            double correctedAspect = fullAspect / transform.projectionAspectCorrection();
            verify(Math.abs(correctedAspect - viewportAspect)<1e-9, "Corrected projection aspect");
            verify(Math.abs(EditorViewportRay.localX((area.left()+area.right())/2.0,area))<1e-6, "Center ray X");
            verify(Math.abs(EditorViewportRay.localY((area.top()+area.bottom())/2.0,area))<1e-6, "Center ray Y");
            for (int y=area.top();y<area.bottom();y+=Math.max(1,area.height()/9)) {
                for (int x=area.left();x<area.right();x+=Math.max(1,area.width()/9)) {
                    float u=EditorViewportRay.localX(x,area);
                    float v=EditorViewportRay.localY(y,area);
                    verify(u>=-1.000001f && u<=1.000001f, "X inside viewport");
                    verify(v>=-1.000001f && v<=1.000001f, "Y inside viewport");
                }
            }
        }
        for (int guiWidth = 601; guiWidth < 1100; guiWidth += 17) {
            for (int guiHeight = 401; guiHeight < 800; guiHeight += 19) {
                int physicalWidth = guiWidth * 3 + (guiWidth % 5);
                int physicalHeight = guiHeight * 3 + (guiHeight % 7);
                EditorViewport.PixelArea pixel = EditorViewport.pixelArea(
                        guiWidth, guiHeight, physicalWidth, physicalHeight);
                double correction = EditorViewport.physicalAspectCorrection(
                        guiWidth, guiHeight, physicalWidth, physicalHeight);
                verify(pixel.left() >= 0 && pixel.right() <= physicalWidth, "Pixel X bounds");
                verify(pixel.top() >= 0 && pixel.bottom() <= physicalHeight, "Pixel Y bounds");
                double corrected = (physicalWidth / (double) physicalHeight) / correction;
                verify(Math.abs(corrected - pixel.width() / (double) pixel.height()) < 1e-9,
                        "Physical aspect must match actual GPU buffer");
            }
        }
        System.out.println("PASS: " + checked + " GPU viewport pixel and local projection checks");
    }
}
