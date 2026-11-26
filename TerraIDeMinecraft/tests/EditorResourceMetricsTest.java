import ru.gravityforest.terrainmorph.client.EditorResourceMetrics;

/** Pure Java lifetime regression, independent of the graphics driver. */
public final class EditorResourceMetricsTest {
    private static int checked;
    private static void check(boolean condition, String message) {
        checked++;
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        check(EditorResourceMetrics.liveTargets() == 0, "Initially no framebuffer");
        check(EditorResourceMetrics.approximateTargetBytes() == 0, "Initially no framebuffer bytes");
        for (int i = 0; i < 5000; i++) {
            int w = i % 3 == 0 ? 1459 : i % 3 == 1 ? 1094 : 730;
            int h = i % 3 == 0 ? 1333 : i % 3 == 1 ? 1000 : 667;
            EditorResourceMetrics.targetCreated(w, h);
            check(EditorResourceMetrics.liveTargets() == 1, "Exactly one live viewport");
            check(EditorResourceMetrics.approximateTargetBytes() == (long) w * h * 8,
                    "GPU texture estimate matches dimensions");
            if (i == 0) {
                EditorResourceMetrics.auxiliaryFboCreated();
                EditorResourceMetrics.auxiliaryFboCreated();
            }
            check(EditorResourceMetrics.auxiliaryFboCount() == 2, "Two composite FBO handles");
            EditorResourceMetrics.targetDeleted();
            check(EditorResourceMetrics.liveTargets() == 0, "Released target after resize");
            check(EditorResourceMetrics.approximateTargetBytes() == 0, "Released target bytes after resize");
        }
        EditorResourceMetrics.auxiliaryFboDeleted();
        EditorResourceMetrics.auxiliaryFboDeleted();
        check(EditorResourceMetrics.auxiliaryFboCount() == 0, "Released compositor handles");
        check(EditorResourceMetrics.display().contains("Java"), "Runtime memory sampling works");
        boolean preventedDoubleAllocate = false;
        EditorResourceMetrics.targetCreated(640, 480);
        try {
            EditorResourceMetrics.targetCreated(640, 480);
        } catch (IllegalStateException expected) {
            preventedDoubleAllocate = true;
        }
        check(preventedDoubleAllocate, "Double allocation detected");
        EditorResourceMetrics.targetDeleted();
        check(EditorResourceMetrics.liveTargets() == 0, "No tracked resources remain");
        System.out.println("PASS: " + checked + " framebuffer lifecycle / memory accounting checks");
    }
}
