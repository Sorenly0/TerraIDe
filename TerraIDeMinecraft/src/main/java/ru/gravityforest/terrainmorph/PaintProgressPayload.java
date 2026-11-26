package ru.gravityforest.terrainmorph;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Server-authoritative progress: 100% is sent only after world edits and history finish. */
public record PaintProgressPayload(int percent, boolean busy, int changedBlocks) implements CustomPayload {
    public static final Id<PaintProgressPayload> ID = new Id<>(Identifier.of("terrainmorph", "paint_progress"));
    public static final PacketCodec<RegistryByteBuf, PaintProgressPayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeVarInt(payload.percent());
                buf.writeBoolean(payload.busy());
                buf.writeVarInt(payload.changedBlocks());
            },
            buf -> new PaintProgressPayload(buf.readVarInt(),buf.readBoolean(),buf.readVarInt()));
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
