package ru.gravityforest.terrainmorph.client;

public final class EditorViewport {
    private EditorViewport() { }

    public record Area(int left, int top, int right, int bottom) {
        public int width() { return right - left; }
        public int height() { return bottom - top; }
        public boolean contains(double x, double y) {
            return x >= left && x < right && y >= top && y < bottom;
        }
    }

    public record PixelArea(int left, int top, int right, int bottom) {
        public int width() { return right - left; }
        public int height() { return bottom - top; }
    }

    public static Area area(int width, int height) {
        int left = EditorLayout.leftEdge(width) + 4;
        int right = EditorLayout.rightX(width) - 7;
        int top = 6;
        int bottom = height - 6;
        if (right - left < 40) {
            left = Math.max(0, width / 2 - 20);
            right = Math.min(width, width / 2 + 20);
        }
        return new Area(left, top, right, bottom);
    }

    public static PixelArea pixelArea(int guiWidth, int guiHeight, int pixelWidth, int pixelHeight) {
        Area viewport = area(guiWidth, guiHeight);
        int left = (int) Math.round(viewport.left() * (double) pixelWidth / guiWidth);
        int top = (int) Math.round(viewport.top() * (double) pixelHeight / guiHeight);
        int right = (int) Math.round(viewport.right() * (double) pixelWidth / guiWidth);
        int bottom = (int) Math.round(viewport.bottom() * (double) pixelHeight / guiHeight);
        return new PixelArea(left, top, right, bottom);
    }

    public static double physicalAspectCorrection(int guiWidth, int guiHeight,
                                                   int pixelWidth, int pixelHeight) {
        if (pixelWidth <= 0 || pixelHeight <= 0) {
            throw new IllegalArgumentException("Framebuffer must have positive dimensions");
        }
        PixelArea view = pixelArea(guiWidth, guiHeight, pixelWidth, pixelHeight);
        if (view.width() <= 0 || view.height() <= 0) {
            throw new IllegalArgumentException("Viewport must have positive dimensions");
        }
        return (pixelWidth / (double) pixelHeight) / (view.width() / (double) view.height());
    }

    public static float debugScale(int width, int height) {
        Area area = area(width, height);
        if (width <= 0 || height <= 0) return 1.0f;
        return Math.min(0.88f, Math.min((area.width() - 6.0f) / width,
                (area.height() - 6.0f) / height));
    }
}
