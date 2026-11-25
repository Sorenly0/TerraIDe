package ru.gravityforest.terrainmorph;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import ru.gravityforest.terrainmorph.core.PaintStrokeTransfer;

/** Bounded segments of one brush stroke, avoiding thousands of chat commands. */
public record PaintStrokePayload(List<Stamp> stamps, boolean finalChunk) implements CustomPayload {
    public static final int CHUNK_SIZE = PaintStrokeTransfer.CHUNK_SIZE;
    private static final Direction[] FACES = Direction.values();
    public record Stamp(BlockPos pos, Direction face) { }
    public static final Id<PaintStrokePayload> ID = new Id<>(Identifier.of("terrainmorph", "paint_stroke"));
    public static final PacketCodec<RegistryByteBuf, PaintStrokePayload> CODEC = PacketCodec.of(
            (payload, buf) -> {
                buf.writeBoolean(payload.finalChunk());
                buf.writeVarInt(payload.stamps().size());
                for (Stamp stamp : payload.stamps()) {
                    buf.writeLong(stamp.pos().asLong());
                    buf.writeByte(stamp.face().ordinal());
                }
            },
            buf -> {
                boolean last = buf.readBoolean();
                int count = buf.readVarInt();
                if (count < 0 || count > CHUNK_SIZE) throw new IllegalArgumentException("Invalid paint batch size");
                List<Stamp> result = new ArrayList<>(count);
                for (int i=0;i<count;i++) {
                    BlockPos pos=BlockPos.fromLong(buf.readLong());
                    int face=buf.readUnsignedByte();
                    if (face>=FACES.length) throw new IllegalArgumentException("Invalid face");
                    result.add(new Stamp(pos,FACES[face]));
                }
                return new PaintStrokePayload(List.copyOf(result),last);
            });
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
