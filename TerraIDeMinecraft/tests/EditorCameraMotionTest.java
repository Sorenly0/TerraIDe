import ru.gravityforest.terrainmorph.client.EditorCameraMotion;

public final class EditorCameraMotionTest {
    private static int checks;

    private static void check(boolean condition, String context) {
        checks++;
        if (!condition) throw new AssertionError(context);
    }

    private static void near(double value, double expected, String context) {
        check(Math.abs(value - expected) < 0.0000001, context + ": " + value);
    }

    public static void main(String[] args) {
        for (int degrees = -720; degrees <= 720; degrees += 15) {
            EditorCameraMotion.Delta forward = EditorCameraMotion.movement(degrees, 1, 0, 0, 10, 0.02, false);
            EditorCameraMotion.Delta backward = EditorCameraMotion.movement(degrees, -1, 0, 0, 10, 0.02, false);
            EditorCameraMotion.Delta right = EditorCameraMotion.movement(degrees, 0, 1, 0, 10, 0.02, false);
            near(forward.x(), -backward.x(), "opposite x");
            near(forward.z(), -backward.z(), "opposite z");
            near(forward.x() * right.x() + forward.z() * right.z(), 0.0, "orthogonal movement");
            near(Math.hypot(forward.x(), forward.z()), .20, "frame distance");
            near(Math.hypot(right.x(), right.z()), .20, "strafe distance");
            check(Double.isFinite(forward.x()) && Double.isFinite(forward.z()), "finite move");
        }
        EditorCameraMotion.Delta zero = EditorCameraMotion.movement(0, 0, 0, 0, 10, .02, false);
        near(zero.x(), 0, "no movement x");
        near(zero.y(), 0, "no movement y");
        near(zero.z(), 0, "no movement z");
        EditorCameraMotion.Delta up = EditorCameraMotion.movement(270, 0, 0, 1, 10, .02, false);
        near(up.y(), .30, "vertical movement");
        EditorCameraMotion.Delta sprint = EditorCameraMotion.movement(0, 1, 0, 0, 10, .02, true);
        near(sprint.z(), .60, "sprint movement");
        EditorCameraMotion.Delta stopped = EditorCameraMotion.movement(90, 1, 0, 0, 10, 0.0, false);
        near(stopped.x(), 0, "zero elapsed");
        EditorCameraMotion.Delta limited = EditorCameraMotion.movement(0, 1, 0, 0, 10, .5, false);
        near(limited.z(), .50, "frame time clamp");
        EditorCameraMotion.Delta normal = EditorCameraMotion.movement(0, 1, 0, 0, 48, .05, false);
        near(normal.z(), 2.4, "default 48 blocks per second");
        EditorCameraMotion.Delta boosted = EditorCameraMotion.movement(0, 1, 0, 0, 48, .05, true);
        near(boosted.z(), 7.2, "Ctrl 144 blocks per second");
        EditorCameraMotion.Delta rise = EditorCameraMotion.movement(0, 0, 0, 1, 48, .05, false);
        near(rise.y(), 3.6, "Space 72 blocks per second");
        EditorCameraMotion.Delta dive = EditorCameraMotion.movement(0, 0, 0, -1, 48, .05, false);
        near(dive.y(), -3.6, "Shift 72 blocks per second");
        System.out.println("PASS: " + checks + " free camera motion checks");
    }
}
