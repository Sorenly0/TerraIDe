package ru.gravityforest.terrainmorph;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

/** Keeps vanilla chunk subscriptions following the free camera, on the logical server. */
public final class EditorCameraSessions {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final long TIMEOUT_NANOS = 10_000_000_000L;

    private EditorCameraSessions() { }

    private static final class Session {
        final GameMode originalMode;
        final ServerWorld originalWorld;
        long lastPacketNanos;

        Session(ServerPlayerEntity player) {
            originalMode = player.getGameMode();
            originalWorld = player.getEntityWorld();
            lastPacketNanos = System.nanoTime();
        }
    }

    public static void accept(ServerPlayerEntity player, EditorCameraPayload request) {
        // Free-flight teleporting is strictly limited to integrated single-player servers.
        // Never allow arbitrary unprivileged clients to teleport on a dedicated server.
        MinecraftServer server = player.getEntityWorld().getServer();
        if (server == null || !server.isSingleplayer()
                || server.getHostProfile() == null
                || !server.getHostProfile().equals(player.getGameProfile())) return;
        if (request.action() != EditorCameraPayload.START
                && request.action() != EditorCameraPayload.MOVE
                && request.action() != EditorCameraPayload.STOP) return;
        UUID id = player.getUuid();
        if (request.action() == EditorCameraPayload.START) {
            Session existing = SESSIONS.get(id);
            if (existing != null) {
                existing.lastPacketNanos = System.nanoTime();
            } else {
                Session session = new Session(player);
                SESSIONS.put(id, session);
                player.changeGameMode(GameMode.SPECTATOR);
            }
            return;
        }
        Session session = SESSIONS.get(id);
        if (session == null) return;
        session.lastPacketNanos = System.nanoTime();
        if (player.getEntityWorld() != session.originalWorld) {
            restore(player);
            return;
        }
        if (request.action() != EditorCameraPayload.MOVE && request.action() != EditorCameraPayload.STOP) return;
        if (valid(request)) {
            double dx = player.getX() - request.x();
            double dy = player.getY() - request.y();
            double dz = player.getZ() - request.z();
            boolean moved = dx * dx + dy * dy + dz * dz > 0.04;
            boolean rotated = Math.abs(player.getYaw() - request.yaw()) > 0.5f
                    || Math.abs(player.getPitch() - request.pitch()) > 0.5f;
            if (moved || rotated || request.action() == EditorCameraPayload.STOP) {
                // false prevents a server teleport from replacing the client's active free camera.
                player.teleport(session.originalWorld, request.x(), request.y(), request.z(),
                        Set.of(), request.yaw(), request.pitch(), false);
                player.setVelocity(Vec3d.ZERO);
            }
        }
        if (request.action() == EditorCameraPayload.STOP) restore(player);
    }

    private static boolean valid(EditorCameraPayload payload) {
        return Double.isFinite(payload.x()) && Double.isFinite(payload.y()) && Double.isFinite(payload.z())
                && Float.isFinite(payload.yaw()) && Float.isFinite(payload.pitch())
                && Math.abs(payload.x()) < 29_999_984 && Math.abs(payload.z()) < 29_999_984
                && payload.y() > -1024 && payload.y() < 4096
                && payload.pitch() >= -90 && payload.pitch() <= 90;
    }

    private static void restore(ServerPlayerEntity player) {
        Session session = SESSIONS.remove(player.getUuid());
        if (session == null) return;
        player.setVelocity(Vec3d.ZERO);
        player.changeGameMode(session.originalMode);
    }

    public static void onDisconnect(ServerPlayerEntity player) { restore(player); }

    public static void serverTick(MinecraftServer server) {
        long now = System.nanoTime();
        // Copy the expired IDs before restoring; restoration removes from SESSIONS.
        java.util.List<UUID> expired = new java.util.ArrayList<>();
        for (Map.Entry<UUID, Session> entry : SESSIONS.entrySet()) {
            if (now - entry.getValue().lastPacketNanos > TIMEOUT_NANOS) expired.add(entry.getKey());
        }
        for (UUID id : expired) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            if (player == null) SESSIONS.remove(id);
            else restore(player);
        }
    }
}
