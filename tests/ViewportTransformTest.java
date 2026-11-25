import ru.gravityforest.terrainmorph.client.EditorViewport;
import ru.gravityforest.terrainmorph.client.EditorViewportTransform;

public final class ViewportTransformTest {
    private static int checks;

    private static void close(double actual, double expected) {
        if (Math.abs(actual - expected) > 0.000001) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
        checks++;
    }

    public static void main(String[] args) {
        int[][] displays = {
                {2560, 1440}, {1920, 1080}, {1280, 720},
                {960, 540}, {800, 600}, {640, 480}, {3440, 1440}
        };
        for (int[] display : displays) {
            int width = display[0];
            int height = display[1];
            EditorViewport.Area area = EditorViewport.area(width, height);
            EditorViewportTransform.Parameters p = EditorViewportTransform.forArea(area, width, height);
            close(p.screenX(0, 1, width), (area.left() + area.right()) / 2.0);
            close(p.screenY(0, 1, height), (area.top() + area.bottom()) / 2.0);
            close(p.screenX(-1, 1, width), area.left());
            close(p.screenX(1, 1, width), area.right());
            close(p.screenY(1, 1, height), area.top());
            close(p.screenY(-1, 1, height), area.bottom());
            close(p.projectionAspectCorrection() * p.scaleX(), p.scaleY());
            if (p.scaleX() >= 1.0 || p.scaleY() >= 1.0) {
                throw new AssertionError("Viewport should be strictly inside screen");
            }
            checks++;
        }
        System.out.println("PASS: " + checks + " viewport projection checks");
    }
}
