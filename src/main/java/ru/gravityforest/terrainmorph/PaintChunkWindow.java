package ru.gravityforest.terrainmorph;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;
import ru.gravityforest.terrainmorph.core.BrushVolume;
import ru.gravityforest.terrainmorph.core.CoordinateChunkWindow;
import ru.gravityforest.terrainmorph.core.NatureBrush;

/** Server-thread-only, non-persistent, reference-counted edit tickets. */
final class PaintChunkWindow implements AutoCloseable {
    private static final int TICKET_RADIUS=0;
    private static final long WAIT_LIMIT_NS=60_000_000_000L;
    private static ChunkTicketType type;
    // Shared leases prevent one player's finish/undo from removing another's ticket.
    private static final Map<ServerWorld,Map<Long,Integer>> REFERENCES=new IdentityHashMap<>();
    static void initialize() {
        if(type==null) type=Registry.register(Registries.TICKET_TYPE,
                Identifier.of("terrainmorph","paint_window"),
                new ChunkTicketType(72_000L,ChunkTicketType.FOR_LOADING));
    }

    private final CoordinateChunkWindow window;
    private long waitingSince;
    private CoordinateChunkWindow.Bounds current,lookahead;
    private int nextScan;
    private long waitingPasses;
    long waitingPasses() { return waitingPasses; }
    PaintChunkWindow(ServerWorld world) {
        window=new CoordinateChunkWindow(new CoordinateChunkWindow.Access() {
            public void acquire(int x,int z) {
                long key=key(x,z);
                Map<Long,Integer> refs=REFERENCES.computeIfAbsent(world,w->new HashMap<>());
                int count=refs.getOrDefault(key,0);
                if(count==0) world.getChunkManager().addTicket(type,new ChunkPos(x,z),TICKET_RADIUS);
                refs.put(key,count+1);
            }
            public void release(int x,int z) {
                Map<Long,Integer> refs=REFERENCES.get(world);
                if(refs==null) return;
                long key=key(x,z);
                int count=refs.getOrDefault(key,0);
                if(count<=1) {
                    if(count==1) world.getChunkManager().removeTicket(type,new ChunkPos(x,z),TICKET_RADIUS);
                    refs.remove(key);
                    if(refs.isEmpty()) REFERENCES.remove(world);
                } else refs.put(key,count-1);
            }
            public boolean loaded(int x,int z) {
                return world.isChunkLoaded(x,z)
                        && world.getChunk(x,z,ChunkStatus.FULL,false) instanceof WorldChunk;
            }
        });
    }
    private static long key(int x,int z) { return ((long)x<<32)|(z&0xffffffffL); }
    void beginPass() { window.beginPass(); }
    private static CoordinateChunkWindow.Bounds bounds(BlockPos pos,Direction face,TerrainBrushSettings settings) {
        int margin=NatureBrush.isNatureTool(settings.studioTool)?8:1;
        int vertical=BrushVolume.halfV(settings.brushShape,settings.radius,settings.brushHeight);
        return CoordinateChunkWindow.Bounds.around(pos.getX(),pos.getZ(),settings.radius,
                vertical,settings.depth,face.getOffsetX(),face.getOffsetZ(),margin);
    }
    boolean prepareBrush(java.util.List<PaintStrokePayload.Stamp> stamps,int index,TerrainBrushSettings settings) {
        var stamp=stamps.get(index);
        var required=bounds(stamp.pos(),stamp.face(),settings);
        boolean moved=!required.equals(current);
        if(moved || index>=nextScan) {
            current=required;
            lookahead=null;
            nextScan=Math.min(stamps.size(),index+64);
            for(int i=index+1;i<nextScan;i++){
                var future=stamps.get(i);
                var candidate=bounds(future.pos(),future.face(),settings);
                if(!candidate.equals(required)){lookahead=candidate;break;}
            }
            window.prepare(required,lookahead);
            if(moved)waitingSince=0;
        }
        return moved;
    }
    boolean prepareHistory(BlockPos pos) {
        int minX=(pos.getX()-1)>>4,maxX=(pos.getX()+1)>>4;
        int minZ=(pos.getZ()-1)>>4,maxZ=(pos.getZ()+1)>>4;
        if(current!=null && current.minX()==minX && current.maxX()==maxX
                && current.minZ()==minZ && current.maxZ()==maxZ)return false;
        current=new CoordinateChunkWindow.Bounds(minX,maxX,minZ,maxZ);
        return prepare(current);
    }
    private boolean prepare(CoordinateChunkWindow.Bounds bounds) {
        boolean changed=window.prepare(bounds);
        if(changed) waitingSince=0;
        return changed;
    }
    boolean ready() {
        if(window.ready()) { waitingSince=0; return true; }
        waitingPasses++;
        long now=System.nanoTime();
        if(waitingSince==0) waitingSince=now;
        else if(now-waitingSince>WAIT_LIMIT_NS)
            throw new IllegalStateException("Чанки не загрузились за 60 секунд; операция остановлена, выполненная часть сохранена.");
        return false;
    }
    @Override public void close() { window.close(); waitingSince=0; current=null; lookahead=null; nextScan=0; }
}
