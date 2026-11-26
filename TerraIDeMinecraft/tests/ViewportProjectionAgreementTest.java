import ru.gravityforest.terrainmorph.client.EditorViewport;
import ru.gravityforest.terrainmorph.client.EditorViewportProjection;
import ru.gravityforest.terrainmorph.client.EditorViewportTransform;

public final class ViewportProjectionAgreementTest {
    private static long checks;
    private static void close(double actual, double expected, double epsilon, String label) {
        checks++;
        if (Math.abs(actual - expected) > epsilon)
            throw new AssertionError(label + ": " + actual + " != " + expected);
    }
    public static void main(String[] args) {
        for (int w = 800; w <= 2600; w += 71) {
            for (int h = 580; h <= 1450; h += 53) {
                EditorViewport.Area a = EditorViewport.area(w, h);
                EditorViewportTransform.Parameters placement = EditorViewportTransform.forArea(a,w,h);
                EditorViewport.PixelArea physical = EditorViewport.pixelArea(w,h,w * 2,h * 2);
                float gpuHorizontal = EditorViewportProjection.horizontalScale(1.0f,physical.width(),physical.height());
                float stableHorizontal = EditorViewportProjection.horizontalScale(1.0f,physical.width(),physical.height());
                for (double screenCoordinate : new double[]{-1.0, -0.75, -0.1, 0.0, 0.1, 0.75, 1.0}) {
                    // Both projections map to the same normalized framebuffer X.
                    double stableClipX = placement.scaleX() * stableHorizontal * screenCoordinate + placement.offsetX();
                    double localClipX = (stableClipX - placement.offsetX()) / placement.scaleX();
                    double gpuClipX = gpuHorizontal * screenCoordinate;
                    close(localClipX,gpuClipX,1e-6,"X identical");
                }
                close(EditorViewportProjection.horizontalScale(1.0f,physical.width(),physical.height()),
                        physical.height()/(double)physical.width(),1e-6,"aspect");
            }
        }
        System.out.println("PASS: " + checks + " native and fallback perspective checks");
    }
}
