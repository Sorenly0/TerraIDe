package ru.gravityforest.terrainmorph.client;
import net.minecraft.client.MinecraftClient;
import ru.gravityforest.terrainmorph.core.HistoryAction;
import ru.gravityforest.terrainmorph.core.HistoryRequestQueue;
/** Keeps requests behind upload and authoritative completion of the stroke. */
final class ClientHistoryController {
    private final HistoryRequestQueue<Object> pending=new HistoryRequestQueue<>(32);
    private boolean serverBusy;
    private long acknowledgementUntil;
    boolean busy(){return serverBusy||!pending.isEmpty()||System.nanoTime()<acknowledgementUntil;}
    void status(boolean busy){serverBusy=busy;acknowledgementUntil=0;}
    void reset(){pending.clear();serverBusy=false;acknowledgementUntil=0;}
    void request(MinecraftClient client,HistoryAction action){
        if(client.world!=null&&client.player!=null&&client.player.networkHandler!=null)
            pending.offer(client.world,action);
    }
    void flush(MinecraftClient client,boolean painting){
        if(painting||client.world==null||client.player==null||client.player.networkHandler==null)return;
        HistoryAction action;
        while((action=pending.pollReady(client.world,false))!=null){
            TerrainMorphClient.send(client,action.command());
            acknowledgementUntil=System.nanoTime()+2_000_000_000L;
        }
    }
}
