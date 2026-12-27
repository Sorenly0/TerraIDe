package ru.gravityforest.terrainmorph.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import ru.gravityforest.terrainmorph.EditorCameraPayload;
import org.lwjgl.glfw.GLFW;

public final class EditorFreeCamera {
    private static OtherClientPlayerEntity camera;
    private static ClientWorld activeWorld;
    private static Vec3d position;
    private static float yaw;
    private static float pitch;
    private static boolean serverSession;
    private static long lastServerSync;
    private static Vec3d lastSentPosition;
    private static float lastSentYaw;
    private static float lastSentPitch;

    private EditorFreeCamera() { }

    public static void activate(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) return;
        if (camera != null && activeWorld == client.world) {
            if (client.getCameraEntity() != camera) client.setCameraEntity(camera);
            synchronizeEntity();
            return;
        }
        deactivate(client);
        activeWorld = client.world;
        position = new Vec3d(client.player.getX(), client.player.getY(), client.player.getZ());
        yaw = client.player.getYaw();
        pitch = client.player.getPitch();
        serverSession = false;
        lastServerSync = 0L;
        lastSentPosition = null;
        camera = new OtherClientPlayerEntity(client.world, client.player.getGameProfile());
        camera.noClip = true;
        camera.setNoGravity(true);
        synchronizeEntity();
        client.setCameraEntity(camera);
    }

    public static void deactivate(MinecraftClient client) {
        if (serverSession && position != null && client != null && client.player != null
                && ClientPlayNetworking.canSend(EditorCameraPayload.ID)) {
            ClientPlayNetworking.send(packet(EditorCameraPayload.STOP));
        }
        serverSession = false;
        lastServerSync = 0L;
        lastSentPosition = null;
        if (client != null && camera != null && client.getCameraEntity() == camera) {
            client.setCameraEntity(client.player);
        }
        camera = null;
        activeWorld = null;
        position = null;
    }

    public static boolean isActive(MinecraftClient client) {
        return client != null && camera != null && position != null
                && client.world == activeWorld && client.getCameraEntity() == camera
                && client.currentScreen instanceof TerrainMorphScreen;
    }

    public static float yaw() { return yaw; }
    public static float pitch() { return pitch; }

    public static void look(double horizontal, double vertical) {
        if (camera == null) return;
        yaw += (float) (horizontal * 0.15);
        pitch = Math.clamp(pitch + (float) (vertical * 0.15), -89.9f, 89.9f);
        synchronizeEntity();
    }

    public static void updateFrame(MinecraftClient client, boolean movementAllowed, int speedSetting, double elapsedSeconds) {
        if (camera == null || client == null || client.world != activeWorld) {
            if (camera != null) deactivate(client);
            return;
        }
        if (client.getCameraEntity() != camera) client.setCameraEntity(camera);
        startServerSession(client);
        if (!movementAllowed || elapsedSeconds <= 0.0) {
            syncServer(false);
            synchronizeEntity();
            return;
        }
        long window = client.getWindow().getHandle();
        int forward = pressed(window, GLFW.GLFW_KEY_W) - pressed(window, GLFW.GLFW_KEY_S);
        int right = pressed(window, GLFW.GLFW_KEY_D) - pressed(window, GLFW.GLFW_KEY_A);
        int up = pressed(window, GLFW.GLFW_KEY_SPACE) - Math.max(pressed(window, GLFW.GLFW_KEY_LEFT_SHIFT), pressed(window, GLFW.GLFW_KEY_RIGHT_SHIFT));
        if (forward == 0 && right == 0 && up == 0) {
            synchronizeEntity();
            syncServer(false);
            return;
        }
        boolean fast = pressed(window, GLFW.GLFW_KEY_LEFT_CONTROL) != 0;
        EditorCameraMotion.Delta delta = EditorCameraMotion.movement(
                yaw, forward, right, up, speedSetting, elapsedSeconds, fast);
        move(new Vec3d(delta.x(), delta.y(), delta.z()));
        syncServer(false);
    }

    public static void move(Vec3d delta) {
        if (camera == null || position == null || delta.lengthSquared() == 0.0) return;
        position = position.add(delta);
        synchronizeEntity();
    }

    public static void syncBeforeBrush() {
        syncServer(true);
    }

    /** Upload a partial stroke near its capture position without resending
     * an unchanged camera on every client tick. */
    public static void syncForStrokeUpload() {
        if(position!=null && (lastSentPosition==null
                || position.squaredDistanceTo(lastSentPosition)>0.04)) syncServer(true);
    }

    private static void startServerSession(MinecraftClient client) {
        if (serverSession || client.player == null || position == null) return;
        // Server advertises the editor channel only when TerraIDE is installed on both sides.
        if (!ClientPlayNetworking.canSend(EditorCameraPayload.ID)) return;
        ClientPlayNetworking.send(packet(EditorCameraPayload.START));
        serverSession = true;
        syncServer(true);
    }

    private static EditorCameraPayload packet(byte action) {
        return new EditorCameraPayload(action, position.x, position.y, position.z, yaw, pitch);
    }

    private static void syncServer(boolean force) {
        if (!serverSession || position == null || !ClientPlayNetworking.canSend(EditorCameraPayload.ID)) return;
        long now = System.nanoTime();
        double distanceSquared = lastSentPosition == null ? Double.POSITIVE_INFINITY
                : position.squaredDistanceTo(lastSentPosition);
        boolean changed = distanceSquared > 36.0 || Math.abs(yaw - lastSentYaw) > 7.0f
                || Math.abs(pitch - lastSentPitch) > 5.0f;
        // Send at most 10 positions per second in normal flight, and heartbeat while idle.
        if (!force && now - lastServerSync < 100_000_000L) return;
        if (!force && !changed && now - lastServerSync < 2_000_000_000L) return;
        // Renew the session on long idle intervals (e.g. after the game loses focus).
        if (now - lastServerSync > 2_000_000_000L) {
            ClientPlayNetworking.send(packet(EditorCameraPayload.START));
        }
        ClientPlayNetworking.send(packet(EditorCameraPayload.MOVE));
        lastSentPosition = position;
        lastSentYaw = yaw;
        lastSentPitch = pitch;
        lastServerSync = now;
    }

    public static Vec3d eyePosition() {
        return camera == null || position == null ? null : camera.getEyePos();
    }

    private static void synchronizeEntity() {
        if (camera == null || position == null) return;
        camera.setPosition(position);
        camera.lastRenderX = position.x;
        camera.lastRenderY = position.y;
        camera.lastRenderZ = position.z;
        camera.setYaw(yaw);
        camera.lastYaw = yaw;
        camera.setPitch(pitch);
        camera.lastPitch = pitch;
    }

    private static int pressed(long window, int key) {
        return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS ? 1 : 0;
    }
}
