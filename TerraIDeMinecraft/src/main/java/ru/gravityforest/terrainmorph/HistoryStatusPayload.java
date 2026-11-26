package ru.gravityforest.terrainmorph;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
/** Separate from paint progress: prevents painting while replay is pending. */
public record HistoryStatusPayload(boolean busy) implements CustomPayload {
    public static final Id<HistoryStatusPayload> ID=new Id<>(Identifier.of("terrainmorph","history_status"));
    public static final PacketCodec<RegistryByteBuf,HistoryStatusPayload> CODEC=PacketCodec.of(
            (payload,buf)->buf.writeBoolean(payload.busy()),buf->new HistoryStatusPayload(buf.readBoolean()));
    @Override public Id<? extends CustomPayload> getId(){return ID;}
}
