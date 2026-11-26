package ru.gravityforest.terrainmorph;
import java.util.*;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import ru.gravityforest.terrainmorph.core.HistoryAction;
import ru.gravityforest.terrainmorph.core.HistoryRequestQueue;
/** Server-owned admission and ordering; one request per player per tick. */
final class HistoryCommandController {
    private final Predicate<UUID> editing;
    private final Map<UUID,HistoryRequestQueue<RegistryKey<World>>> pending=new LinkedHashMap<>();
    HistoryCommandController(Predicate<UUID> editing){this.editing=editing;}
    boolean pending(UUID player){return pending.containsKey(player);}
    int request(ServerCommandSource source,HistoryAction action){
        if(!TerrainMorphMod.check(source)||!source.hasPermissionLevel(2))return 0;
        var player=source.getPlayer();var id=player.getUuid();
        var queue=pending.computeIfAbsent(id,key->new HistoryRequestQueue<>(32));
        if(!queue.offer(source.getWorld().getRegistryKey(),action)){
            TerrainMorphMod.error(source,"Очередь истории заполнена.");return 0;
        }
        status(player,true);return 1;
    }
    void tick(MinecraftServer server){
        var it=pending.entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();var id=entry.getKey();var queue=entry.getValue();
            var player=server.getPlayerManager().getPlayer(id);
            if(player==null){it.remove();continue;}
            if(editing.test(id))continue;
            var source=player.getCommandSource();
            if(!source.hasPermissionLevel(2))queue.clear();
            var action=queue.pollReady(source.getWorld().getRegistryKey(),false);
            if(action!=null)try {
                switch(action){
                    case UNDO -> TerrainEditHistory.undo(source);
                    case REDO -> TerrainEditHistory.redo(source);
                    case CLEAR -> TerrainEditHistory.clearHistory(source);
                }
            }catch(RuntimeException ex){TerrainMorphMod.error(source,"Ошибка истории: "+ex.getMessage());}
            if(queue.isEmpty()&&!editing.test(id)){it.remove();status(player,false);}
        }
    }
    void disconnect(UUID id){pending.remove(id);}
    void clear(){pending.clear();}
    private static void status(ServerPlayerEntity player,boolean busy){
        if(ServerPlayNetworking.canSend(player,HistoryStatusPayload.ID))
            ServerPlayNetworking.send(player,new HistoryStatusPayload(busy));
    }
}
