package ru.gravityforest.terrainmorph.client;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import org.lwjgl.glfw.GLFW;

/** Owns mouse capture, reusable native query buffers and frame timing. */
final class EditorCameraController {
    private boolean cameraDrag,cursorCaptured;
    private double originalCursorX,originalCursorY,lastCameraMouseX,lastCameraMouseY;
    private long lastFreeCameraFrame;
    private final double[] mouseX=new double[1],mouseY=new double[1];
    boolean dragging(){return cameraDrag;}
    boolean captured(){return cursorCaptured;}
    void resetFrame(){lastFreeCameraFrame=0;}
    void capture(MinecraftClient client,Click click) {
        if (client == null) return;
        long handle = client.getWindow().getHandle();
        double scale = client.getWindow().getScaleFactor();
        originalCursorX = click.x() * scale;
        originalCursorY = click.y() * scale;
        cameraDrag = true;
        cursorCaptured = true;
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        GLFW.glfwGetCursorPos(handle, mouseX, mouseY);
        lastCameraMouseX = mouseX[0];
        lastCameraMouseY = mouseY[0];
        if (GLFW.glfwRawMouseMotionSupported()) {
            boolean raw = client.options.getRawMouseInput().getValue();
            GLFW.glfwSetInputMode(handle, GLFW.GLFW_RAW_MOUSE_MOTION, raw ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
        }
    }
    private void look(MinecraftClient client,boolean invertCamera) {
        if (!cursorCaptured || !cameraDrag || client == null) return;
        long handle = client.getWindow().getHandle();
        if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE
                || GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            release(client);
            return;
        }
        GLFW.glfwGetCursorPos(handle, mouseX, mouseY);
        double dx = Math.clamp(mouseX[0] - lastCameraMouseX, -100.0, 100.0);
        double dy = Math.clamp(mouseY[0] - lastCameraMouseY, -100.0, 100.0);
        lastCameraMouseX = mouseX[0];
        lastCameraMouseY = mouseY[0];
        if (dx == 0.0 && dy == 0.0) return;
        double scale = client.getWindow().getScaleFactor();
        double sensitivity = client.options.getMouseSensitivity().getValue();
        double horizontal = EditorLookMath.cursorDelta(dx / scale, scale, sensitivity);
        double vertical = EditorLookMath.cursorDelta(dy / scale, scale, sensitivity);
        if (invertCamera) { horizontal = -horizontal; vertical = -vertical; }
        if (client.options.getInvertMouseY().getValue()) vertical = -vertical;
        EditorFreeCamera.look(horizontal, vertical);
    }

    void release(MinecraftClient client) {
        cameraDrag = false;
        if (!cursorCaptured || client == null) return;
        cursorCaptured = false;
        long handle = client.getWindow().getHandle();
        if (GLFW.glfwRawMouseMotionSupported())
            GLFW.glfwSetInputMode(handle, GLFW.GLFW_RAW_MOUSE_MOTION, GLFW.GLFW_FALSE);
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        GLFW.glfwSetCursorPos(handle, originalCursorX, originalCursorY);
    }

    void updateFrame(MinecraftClient client,boolean movement,int speed,boolean shift,boolean invert) {
        long frameTime = System.nanoTime();
        if (client != null) {
            look(client,invert);
            double elapsed = lastFreeCameraFrame == 0 ? 0.0 : Math.clamp((frameTime - lastFreeCameraFrame) * 1.0e-9, 0.0, 0.05);
            EditorFreeCamera.updateFrame(client, movement,speed,elapsed,shift);
        }
        lastFreeCameraFrame = frameTime;
    }


}
