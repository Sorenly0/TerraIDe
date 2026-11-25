package ru.gravityforest.terrainmorph;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Single ordered channel for the editor's server-side chunk anchor and exit position. */
public record EditorCameraPayload(byte action, double x, double y, double z, float yaw, float pitch)
        implements CustomPayload {
    public static final byte START = 0;
    public static final byte MOVE = 1;
    public static final byte STOP = 2;

    public static final Id<EditorCameraPayload> ID = new Id<>(Identifier.of("terrainmorph", "editor_camera"));
    public static final PacketCodec<RegistryByteBuf, EditorCameraPayload> CODEC = PacketCodec.of(
            (payload, buffer) -> {
                buffer.writeByte(payload.action());
                buffer.writeDouble(payload.x());
                buffer.writeDouble(payload.y());
                buffer.writeDouble(payload.z());
                buffer.writeFloat(payload.yaw());
                buffer.writeFloat(payload.pitch());
            },
            buffer -> new EditorCameraPayload(buffer.readByte(), buffer.readDouble(), buffer.readDouble(),
                    buffer.readDouble(), buffer.readFloat(), buffer.readFloat()));

    @Override
    public Id<? extends CustomPayload> getId() { return ID; }
}
