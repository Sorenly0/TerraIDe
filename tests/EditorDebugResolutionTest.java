import ru.gravityforest.terrainmorph.client.EditorDebugResolution;

public final class EditorDebugResolutionTest {
    public static void main(String[] args) {
        check("Display: 2560x1369 (NVIDIA Corporation)", "Display: 1459x1333 (NVIDIA Corporation)", 1459, 1333);
        check("Display: 2560x1369 (NVIDIA Corporation)", "Display: 1094x1000 (NVIDIA Corporation)", 1094, 1000);
        check("Display: 2560x1369 (NVIDIA Corporation)", "Display: 730x667 (NVIDIA Corporation)", 730, 667);
        check("Display: 2560x1369 (NVIDIA Corporation)", "Display: 2560x1369 (NVIDIA Corporation)", 0, 0);
        check("CPU: 12x 12th Gen Intel", "CPU: 12x 12th Gen Intel", 1459, 1333);
        check("OpenGL 3.3.0 NVIDIA", "OpenGL 3.3.0 NVIDIA", 1459, 1333);
        check("Display: 2560 × 1369 (NVIDIA Corporation)", "Display: 1459x1333 (NVIDIA Corporation)", 1459, 1333);
        check("Display:2560x1369", "Display:1459x1333", 1459, 1333);
        check("display: 2560x1369", "display: 1459x1333", 1459, 1333);
        System.out.println("EditorDebugResolutionTest PASS");
    }
    private static void check(String original, String expected, int w, int h) {
        String changed = EditorDebugResolution.replaceDisplayResolution(original, w, h);
        if (!expected.equals(changed)) throw new AssertionError(original + " -> " + changed + "; expected " + expected);
    }
}
