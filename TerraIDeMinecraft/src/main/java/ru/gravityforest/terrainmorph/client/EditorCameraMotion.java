package ru.gravityforest.terrainmorph.client;

public final class EditorCameraMotion {
    private EditorCameraMotion() { }

    public record Delta(double x, double y, double z) { }

    public static Delta movement(float yaw, int forward, int right, int up,
                                 int speedSetting, double elapsedSeconds, boolean fast) {
        double angle = Math.toRadians(yaw);
        double sine = Math.sin(angle);
        double cosine = Math.cos(angle);
        double x = -sine * forward - cosine * right;
        double z = cosine * forward - sine * right;
        double length = Math.sqrt(x * x + up * up + z * z);
        if (length == 0.0 || elapsedSeconds <= 0.0) return new Delta(0.0, 0.0, 0.0);
        double seconds = Math.max(0.0, Math.min(0.05, elapsedSeconds));
        double speed = Math.max(5, Math.min(120, speedSetting)) * seconds;
        if (fast) speed *= 3.0;
        // Landscapes are hundreds of blocks tall: vertical travel must not feel slower.
        return new Delta(x / length * speed, up / length * speed * 1.5, z / length * speed);
    }
}
