package ru.gravityforest.terrainmorph.client;

public final class ViewportRayConsistencyTest {
    private static long checked;

    private static void check(boolean condition, String message) {
        checked++;
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        for (int width : new int[] {640, 854, 1280, 1600, 1920, 2560}) {
            for (int height : new int[] {480, 720, 900, 1080, 1440}) {
                EditorViewport.Area visible = EditorViewport.area(width, height);
                check(visible.left() >= 0 && visible.right() <= width, "Horizontal bounds");
                check(visible.top() >= 0 && visible.bottom() <= height, "Vertical bounds");
                check(visible.width() > 0 && visible.height() > 0, "Positive viewport");
                double[] xs = {visible.left(), visible.left()+1, (visible.left()+visible.right())/2.0, visible.right()-1};
                double[] ys = {visible.top(), visible.top()+1, (visible.top()+visible.bottom())/2.0, visible.bottom()-1};
                for (double x : xs) for (double y : ys) {
                    check(visible.contains(x, y), "Visible position outside viewport");
                    float ndcX = EditorViewportRay.ndcX(x, width);
                    float ndcY = EditorViewportRay.ndcY(y, height);
                    check(Math.abs(ndcX - (2.0*x/width - 1.0)) < 1e-6, "X projection mismatch");
                    check(Math.abs(ndcY - (1.0 - 2.0*y/height)) < 1e-6, "Y projection mismatch");
                }
                EditorViewport.PixelArea pixels = EditorViewport.pixelArea(width,height,width,height);
                check(pixels.left()==visible.left() && pixels.right()==visible.right(),"Pixel area X");
                check(pixels.top()==visible.top() && pixels.bottom()==visible.bottom(),"Pixel area Y");
            }
        }
        check(EditorViewportRay.ndcX(0,1920)==-1f,"left edge");
        check(EditorViewportRay.ndcX(1920,1920)==1f,"right edge");
        check(EditorViewportRay.ndcY(0,1080)==1f,"top edge");
        check(EditorViewportRay.ndcY(1080,1080)==-1f,"bottom edge");
        System.out.println("PASS: " + checked + " viewport geometry and cursor rays");
    }
}
