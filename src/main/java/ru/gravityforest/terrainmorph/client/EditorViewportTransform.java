package ru.gravityforest.terrainmorph.client;

public final class EditorViewportTransform {
    private EditorViewportTransform() { }

    public record Parameters(double scaleX, double scaleY, double offsetX, double offsetY) {
        public double projectionAspectCorrection() {
            return scaleY / scaleX;
        }

        public double screenX(double clipX, double clipW, int screenWidth) {
            return (1.0 + scaleX * clipX / clipW + offsetX) * screenWidth * 0.5;
        }

        public double screenY(double clipY, double clipW, int screenHeight) {
            return (1.0 - scaleY * clipY / clipW - offsetY) * screenHeight * 0.5;
        }
    }

    public static Parameters forArea(EditorViewport.Area area, int screenWidth, int screenHeight) {
        if (screenWidth < 1 || screenHeight < 1 || area.width() < 1 || area.height() < 1
                || area.left() < 0 || area.top() < 0
                || area.right() > screenWidth || area.bottom() > screenHeight) {
            throw new IllegalArgumentException("Viewport must fit inside a positive screen area");
        }
        double scaleX = area.width() / (double) screenWidth;
        double scaleY = area.height() / (double) screenHeight;
        double offsetX = (area.left() + area.right()) / (double) screenWidth - 1.0;
        double offsetY = 1.0 - (area.top() + area.bottom()) / (double) screenHeight;
        return new Parameters(scaleX, scaleY, offsetX, offsetY);
    }
}
