from pathlib import Path
import tempfile, subprocess
src=Path(__file__).resolve().parents[1]/'src/main/java/ru/gravityforest/terrainmorph'
files={
'it/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap.java':'''package it.unimi.dsi.fastutil.longs;
import java.util.*;public class Long2ObjectLinkedOpenHashMap<V>{private final LinkedHashMap<Long,V> values=new LinkedHashMap<>();public V get(long key){return values.get(key);} public V put(long key,V value){return values.put(key,value);} public boolean containsKey(long key){return values.containsKey(key);}public int size(){return values.size();}public Collection<V> values(){return values.values();}}''',
'net/minecraft/block/BlockState.java':'''package net.minecraft.block;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.fluid.FluidState;
public final class BlockState {
 public static int cubeChecks;
 public final String id; public final int opacity,luminance; public final boolean entity,full,fluid;
 public BlockState(String id,int opacity,int luminance,boolean entity,boolean full,boolean fluid){this.id=id;this.opacity=opacity;this.luminance=luminance;this.entity=entity;this.full=full;this.fluid=fluid;}
 public int getLuminance(){return luminance;} public int getOpacity(){return opacity;} public boolean hasBlockEntity(){return entity;} public boolean isFullCube(ServerWorld world,BlockPos pos){cubeChecks++;return full;} public FluidState getFluidState(){return new FluidState(fluid);}
}''',
'net/minecraft/fluid/FluidState.java':'''package net.minecraft.fluid; public record FluidState(boolean fluid) { public boolean isEmpty(){return !fluid;} }''',
'net/minecraft/util/math/BlockPos.java':'''package net.minecraft.util.math;
public class BlockPos {protected int x,y,z;public BlockPos(int x,int y,int z){this.x=x;this.y=y;this.z=z;} public int getX(){return x;}public int getY(){return y;}public int getZ(){return z;} public long asLong(){return ((long)x & 0x3ffffffL)<<38 | ((long)z & 0x3ffffffL)<<12 | (y & 0xfffL);} public static BlockPos fromLong(long p){return new BlockPos(unpackLongX(p),unpackLongY(p),unpackLongZ(p));} public static int unpackLongX(long p){return (int)(p>>38);} public static int unpackLongY(long p){return (int)(p<<52>>52);} public static int unpackLongZ(long p){return (int)(p<<26>>38);} public BlockPos toImmutable(){return new BlockPos(x,y,z);} public static class Mutable extends BlockPos {public Mutable(){super(0,0,0);} public Mutable set(int a,int b,int c){x=a;y=b;z=c;return this;}}}''',
'net/minecraft/world/chunk/Chunk.java':'''package net.minecraft.world.chunk; public class Chunk{}''',
'net/minecraft/world/chunk/ChunkStatus.java':'''package net.minecraft.world.chunk;public class ChunkStatus {public static final ChunkStatus FULL=new ChunkStatus();}''',
'net/minecraft/world/chunk/WorldChunk.java':'''package net.minecraft.world.chunk;
import java.util.*;import net.minecraft.block.BlockState;import net.minecraft.util.math.BlockPos;
public final class WorldChunk extends Chunk{
 private final Map<String,BlockState> blocks=new HashMap<>(); public int reads,writes,saves; public boolean ignoreWrites;
 private static String key(BlockPos p){return p.getX()+","+p.getY()+","+p.getZ();}
 public void seed(BlockPos p,BlockState s){blocks.put(key(p),s);} public BlockState getBlockState(BlockPos p){reads++;return blocks.get(key(p));}
 public BlockState setBlockState(BlockPos p,BlockState s,int flags){writes++;BlockState old=blocks.get(key(p));if(ignoreWrites)return null;blocks.put(key(p),s);return old;}
 public void markNeedsSaving(){saves++;}
}''',
'net/minecraft/server/world/ServerChunkManager.java':'''package net.minecraft.server.world;import net.minecraft.util.math.BlockPos;public class ServerChunkManager{public int updates;public void markForUpdate(BlockPos pos){updates++;}}''',
'net/minecraft/server/world/ServerWorld.java':'''package net.minecraft.server.world;
import java.util.*;import net.minecraft.world.chunk.*;import net.minecraft.util.math.BlockPos;
public class ServerWorld extends net.minecraft.world.World{private final Map<Long,WorldChunk> chunks=new HashMap<>();public int chunkRequests,loads,wrongGenerate; public final Set<BlockPos> positionObjects=Collections.newSetFromMap(new IdentityHashMap<>());
 public final ServerChunkManager manager=new ServerChunkManager();
 public net.minecraft.registry.RegistryKey<net.minecraft.world.World> getRegistryKey(){return new net.minecraft.registry.RegistryKey<>("overworld");}
 public boolean setBlockState(BlockPos pos,net.minecraft.block.BlockState state,int flags){positionObjects.add(pos);WorldChunk chunk=chunks.get(key(pos.getX()>>4,pos.getZ()>>4));if(chunk==null)return false;chunk.setBlockState(pos,state,flags);return true;}
 private static long key(int x,int z){return ((long)x<<32)|(z&0xffffffffL);}public void load(int x,int z,WorldChunk c){chunks.put(key(x,z),c);} public void unload(int x,int z){chunks.remove(key(x,z));}
 public boolean isChunkLoaded(int x,int z){loads++;return chunks.containsKey(key(x,z));}
 public Chunk getChunk(int x,int z,ChunkStatus status,boolean create){chunkRequests++;if(create)wrongGenerate++;return chunks.get(key(x,z));}
 public ServerChunkManager getChunkManager(){return manager;}
}''',

'net/minecraft/world/World.java':'''package net.minecraft.world; public class World {}''',
'net/minecraft/registry/RegistryKey.java':'''package net.minecraft.registry; public record RegistryKey<T>(String value) {}''',
'net/minecraft/server/network/ServerPlayerEntity.java':'''package net.minecraft.server.network; import java.util.UUID; import net.minecraft.server.command.ServerCommandSource;import net.minecraft.server.world.ServerWorld; public record ServerPlayerEntity(UUID uuid,ServerWorld world) {public UUID getUuid(){return uuid;} public ServerWorld getEntityWorld(){return world;} public ServerCommandSource getCommandSource(){return new ServerCommandSource(world,this);}}''',
'net/minecraft/server/command/ServerCommandSource.java':'''package net.minecraft.server.command;
import net.minecraft.server.world.ServerWorld;import net.minecraft.server.network.ServerPlayerEntity;
public record ServerCommandSource(ServerWorld world,ServerPlayerEntity player){public ServerWorld getWorld(){return world;}public ServerPlayerEntity getPlayer(){return player;}public boolean hasPermissionLevel(int level){return true;}}''',
'net/minecraft/server/MinecraftServer.java':'''package net.minecraft.server;import java.util.*;import net.minecraft.server.network.ServerPlayerEntity;public class MinecraftServer{public final PlayerManager manager=new PlayerManager();public PlayerManager getPlayerManager(){return manager;}public static class PlayerManager{private final Map<UUID,ServerPlayerEntity> users=new HashMap<>();public void add(ServerPlayerEntity p){users.put(p.getUuid(),p);}public ServerPlayerEntity getPlayer(UUID id){return users.get(id);}}}''',
'ru/gravityforest/terrainmorph/PaintChunkWindow.java':'''package ru.gravityforest.terrainmorph;
import net.minecraft.server.world.ServerWorld;import net.minecraft.util.math.BlockPos;
final class PaintChunkWindow implements AutoCloseable {
 private final ServerWorld world;private int x,z;private boolean prepared;
 PaintChunkWindow(ServerWorld world){this.world=world;}
 void beginPass(){}
 boolean prepareHistory(BlockPos p){x=p.getX()>>4;z=p.getZ()>>4;prepared=true;return true;}
 boolean ready(){return prepared&&world.isChunkLoaded(x,z);}
 public void close(){prepared=false;}
}''',
'ru/gravityforest/terrainmorph/HistoryStatusPayload.java':'''package ru.gravityforest.terrainmorph;
public record HistoryStatusPayload(boolean busy){public static final Object ID=new Object();}''',
'net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking.java':'''package net.fabricmc.fabric.api.networking.v1;
import net.minecraft.server.network.ServerPlayerEntity;import ru.gravityforest.terrainmorph.HistoryStatusPayload;
public final class ServerPlayNetworking {
 public static boolean busy;
 public static boolean canSend(ServerPlayerEntity p,Object id){return true;}
 public static void send(ServerPlayerEntity p,HistoryStatusPayload payload){busy=payload.busy();}
}''',
'ru/gravityforest/terrainmorph/HistoryTestSupport.java':'''package ru.gravityforest.terrainmorph;
import net.minecraft.server.MinecraftServer;import net.minecraft.server.command.ServerCommandSource;
final class HistoryTestSupport {
 static void drain(ServerCommandSource source){
  MinecraftServer server=new MinecraftServer();server.getPlayerManager().add(source.getPlayer());
  int guard=0;while(TerrainEditHistory.isBusy(source.getPlayer().getUuid())&&guard++<100)TerrainEditHistory.serverTick(server);
  if(TerrainEditHistory.isBusy(source.getPlayer().getUuid()))throw new AssertionError("small task did not finish");
 }
}''',
'ru/gravityforest/terrainmorph/HistoryCommandControllerMockTest.java':'''package ru.gravityforest.terrainmorph;
import java.util.*;import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.block.BlockState;import net.minecraft.server.MinecraftServer;import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;import net.minecraft.util.math.BlockPos;import net.minecraft.world.chunk.WorldChunk;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;import ru.gravityforest.terrainmorph.core.HistoryAction;
public final class HistoryCommandControllerMockTest {
 static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
 public static void main(String[] args){
  ServerWorld world=new ServerWorld();MinecraftServer server=new MinecraftServer();
  UUID id=UUID.randomUUID();var player=new ServerPlayerEntity(id,world);server.getPlayerManager().add(player);
  var source=player.getCommandSource();var painting=new AtomicBoolean(true);
  var controller=new HistoryCommandController(key->painting.get()||TerrainEditHistory.isBusy(key));
  BlockPos pos=new BlockPos(16,64,0);WorldChunk chunk=new WorldChunk();
  BlockState before=new BlockState("stone",15,0,false,true,false),after=new BlockState("andesite",15,0,false,true,false);
  chunk.seed(pos,after);
  check(controller.request(source,HistoryAction.UNDO)==1,"undo while painting");
  check(controller.request(source,HistoryAction.REDO)==1,"queued redo");
  controller.tick(server);check(controller.pending(id)&&ServerPlayNetworking.busy,"waiting for stroke");
  // Commit only when the original paint operation finishes; target chunk is not loaded yet.
  TerrainEditHistory.commit(id,world.getRegistryKey(),List.of(new TerrainEditHistory.Change(pos,before,after)),false);
  painting.set(false);controller.tick(server);
  check(TerrainEditHistory.isBusy(id)&&controller.pending(id),"undo waits for chunk");
  for(int i=0;i<3;i++){TerrainEditHistory.serverTick(server);controller.tick(server);}
  check(chunk.getBlockState(pos)==after&&TerrainEditHistory.isBusy(id),"no skipped missing entry");
  world.load(1,0,chunk);
  for(int i=0;i<100&&TerrainEditHistory.isBusy(id);i++)TerrainEditHistory.serverTick(server);
  check(!TerrainEditHistory.isBusy(id)&&chunk.getBlockState(pos)==before,"undo resumed");
  for(int i=0;i<100&&controller.pending(id);i++){controller.tick(server);TerrainEditHistory.serverTick(server);}
  check(!controller.pending(id)&&!ServerPlayNetworking.busy&&chunk.getBlockState(pos)==after,"queued redo finished");
  check(world.wrongGenerate==0,"no synchronous generation");
  TerrainEditHistory.clearPlayer(id);System.out.println("HistoryCommandControllerMockTest passed");
 }
}''',
'ru/gravityforest/terrainmorph/TerrainMorphMod.java':'''package ru.gravityforest.terrainmorph;
import net.minecraft.server.command.ServerCommandSource;
public class TerrainMorphMod {
 static boolean check(ServerCommandSource source){return true;}
 static void info(ServerCommandSource source,String message){}
 static void error(ServerCommandSource source,String message){}
 static void resetGradientSession(ServerCommandSource source){}
 static long remainingTickNanos(long now){return 8_000_000L;}
}''',
'ru/gravityforest/terrainmorph/CompactHistoryMockTest.java':'''package ru.gravityforest.terrainmorph;
import java.util.*;import net.minecraft.block.BlockState;import net.minecraft.server.world.ServerWorld;import net.minecraft.server.command.ServerCommandSource;import net.minecraft.server.network.ServerPlayerEntity;import net.minecraft.util.math.BlockPos;import net.minecraft.world.chunk.WorldChunk;
public final class CompactHistoryMockTest {
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
 public static void main(String[] args){
  ServerWorld world = new ServerWorld(); WorldChunk chunk=new WorldChunk();world.load(0,0,chunk);
  BlockState original=new BlockState("original",15,0,false,true,false),replaced=new BlockState("replaced",15,0,false,true,false),second=new BlockState("second",15,0,false,true,false);
  BlockPos.Mutable mutable=new BlockPos.Mutable().set(3,67,5);
  StrokeChanges changes=new StrokeChanges();
  changes.record(mutable,original,replaced);
  check(changes.containsKey(mutable) && changes.size()==1,"initial journal entry");
  changes.record(mutable,second,second);
  check(changes.size()==1,"reuse original entry");
  check(changes.snapshotNetChanges().beforeAt(0)==original
     && changes.snapshotNetChanges().afterAt(0)==second,"preserve before");
  mutable.set(11,70,13);
  check(changes.snapshotNetChanges().coordinateAt(0)==new BlockPos(3,67,5).asLong(),
       "stable packed position when mutable cursor moves");
  BlockPos p=new BlockPos(2,68,3);chunk.seed(p,replaced);
  BlockPos p2=new BlockPos(4,68,3);chunk.seed(p2,original);
  UUID id=UUID.randomUUID();ServerPlayerEntity player=new ServerPlayerEntity(id,world);ServerCommandSource source=player.getCommandSource();
  int committed=TerrainEditHistory.commit(id,world.getRegistryKey(),List.of(
    new TerrainEditHistory.Change(p,original,replaced),new TerrainEditHistory.Change(p2,original,original)),false);
  check(committed==1,"net-change filtering");
  check(TerrainEditHistory.undo(source)==1,"undo count");
  HistoryTestSupport.drain(source);
  check(chunk.getBlockState(p)==original,"undo state");
  check(TerrainEditHistory.redo(source)==1,"redo count");
  HistoryTestSupport.drain(source);
  check(chunk.getBlockState(p)==replaced,"redo state");
  // Actual paint-job path now commits the dense active journal directly.
  BlockPos p3=new BlockPos(5,68,3);chunk.seed(p3,replaced);
  StrokeChanges paint=new StrokeChanges();
  paint.record(p3,original,replaced);
  paint.record(p3,second,replaced); // first before-state must survive
  check(TerrainEditHistory.commit(id,world.getRegistryKey(),paint.snapshotNetChanges(),false)==1,"dense commit");
  check(TerrainEditHistory.undo(source)==1,"dense undo");
  HistoryTestSupport.drain(source);
  check(chunk.getBlockState(p3)==original,"dense undo restores original");
  check(TerrainEditHistory.redo(source)==1,"dense redo");
  HistoryTestSupport.drain(source);
  check(chunk.getBlockState(p3)==replaced,"dense redo restores replacement");
  System.out.println("CompactHistoryMockTest passed");
 }
}''',
'ru/gravityforest/terrainmorph/HistoryCachedReadsTest.java':'''package ru.gravityforest.terrainmorph;
import java.util.*;import net.minecraft.block.BlockState;import net.minecraft.server.world.ServerWorld;import net.minecraft.server.command.ServerCommandSource;import net.minecraft.server.network.ServerPlayerEntity;import net.minecraft.util.math.BlockPos;import net.minecraft.world.chunk.WorldChunk;
public final class HistoryCachedReadsTest {
 private static void check(boolean condition,String title){if(!condition)throw new AssertionError(title);}
 public static void main(String[] args){
  ServerWorld world=new ServerWorld();WorldChunk chunk=new WorldChunk();world.load(0,0,chunk);
  BlockState before=new BlockState("stone",15,0,false,true,false),after=new BlockState("andesite",15,0,false,true,false);
  BlockPos a=new BlockPos(1,64,1),b=new BlockPos(2,65,2),c=new BlockPos(3,65,3);
  for(BlockPos p:List.of(a,b,c))chunk.seed(p,after);
  UUID uuid=UUID.randomUUID();ServerCommandSource source=new ServerCommandSource(world,new ServerPlayerEntity(uuid,world));
  TerrainEditHistory.commit(uuid,world.getRegistryKey(),List.of(new TerrainEditHistory.Change(a,before,after),new TerrainEditHistory.Change(b,before,after),new TerrainEditHistory.Change(c,before,after)),false);
  int count=TerrainEditHistory.undo(source);
  check(count>0,"undo accepted");HistoryTestSupport.drain(source);int undoRequests=world.chunkRequests;check(undoRequests>=1,"undo loaded chunk");
  check(chunk.getBlockState(a)==before && chunk.getBlockState(b)==before,"undo states");
  count=TerrainEditHistory.redo(source);
  check(count>0,"redo accepted");HistoryTestSupport.drain(source);check(world.chunkRequests>undoRequests,"redo revalidated chunk");
  check(chunk.getBlockState(a)==after && chunk.getBlockState(c)==after,"redo states");
  check(world.positionObjects.size()==2,"one reusable position per undo/redo task");
  System.out.println("HistoryCachedReadsTest passed");
 }
}''',
'ru/gravityforest/terrainmorph/HistoryAsyncMockTest.java':'''package ru.gravityforest.terrainmorph;
import java.util.*;import net.minecraft.block.BlockState;import net.minecraft.server.MinecraftServer;import net.minecraft.server.world.ServerWorld;import net.minecraft.server.command.ServerCommandSource;import net.minecraft.server.network.ServerPlayerEntity;import net.minecraft.util.math.BlockPos;import net.minecraft.world.chunk.WorldChunk;
public final class HistoryAsyncMockTest {
 static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
 public static void main(String[] args){
  ServerWorld world=new ServerWorld();BlockState before=new BlockState("stone",15,0,false,true,false),after=new BlockState("andesite",15,0,false,true,false);
  List<TerrainEditHistory.Change> changes=new ArrayList<>();
  for(int i=0;i<6500;i++){int cx=i>>4;net.minecraft.world.chunk.Chunk chunk=world.getChunk(cx,0,net.minecraft.world.chunk.ChunkStatus.FULL,false);WorldChunk w; if(chunk==null){w=new WorldChunk();world.load(cx,0,w);} else w=(WorldChunk)chunk;BlockPos pos=new BlockPos(i,63,0);w.seed(pos,after);changes.add(new TerrainEditHistory.Change(pos,before,after));}
  UUID id=UUID.randomUUID();ServerPlayerEntity player=new ServerPlayerEntity(id,world);MinecraftServer server=new MinecraftServer();server.getPlayerManager().add(player);ServerCommandSource source=player.getCommandSource();
  TerrainEditHistory.commit(id,world.getRegistryKey(),changes,false);
  check(TerrainEditHistory.undo(source)==1,"large undo enqueued");check(TerrainEditHistory.isBusy(id),"busy before ticks");
  check(TerrainEditHistory.redo(source)==0,"reject conflicting redo");
  int passes=0;while(TerrainEditHistory.isBusy(id)&&passes++<400)TerrainEditHistory.serverTick(server);
  check(!TerrainEditHistory.isBusy(id),"large undo completes");check(passes>1,"sliced processing");
  for(TerrainEditHistory.Change c:changes){BlockState actual=world.getChunk(c.pos().getX()>>4,0,net.minecraft.world.chunk.ChunkStatus.FULL,false) instanceof WorldChunk wc?wc.getBlockState(c.pos()):null;check(actual==before,"undo source state");}
  check(TerrainEditHistory.redo(source)==1,"large redo enqueued");
  passes=0;while(TerrainEditHistory.isBusy(id)&&passes++<400)TerrainEditHistory.serverTick(server);
  check(!TerrainEditHistory.isBusy(id),"large redo completes");
  for(TerrainEditHistory.Change c:changes){WorldChunk w=(WorldChunk)world.getChunk(c.pos().getX()>>4,0,net.minecraft.world.chunk.ChunkStatus.FULL,false);check(w.getBlockState(c.pos())==after,"redo source state");}
  check(world.wrongGenerate==0,"never generate");
  check(world.positionObjects.size()==2,"async history reuses one cursor across slices");
  System.out.println("HistoryAsyncMockTest passed ticks="+passes);
 }
}''',
'ru/gravityforest/terrainmorph/HotChunkCacheTest.java':'''package ru.gravityforest.terrainmorph;
import net.minecraft.server.world.ServerWorld;import net.minecraft.world.chunk.WorldChunk;
public final class HotChunkCacheTest {
 static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
 public static void main(String[] args){
  LoadedWorldChunkCache cache=new LoadedWorldChunkCache();ServerWorld world=new ServerWorld();
  WorldChunk primary=new WorldChunk();world.load(0,0,primary);
  for(int i=0;i<20000;i++){
   check(cache.get(world,0,0)==primary,"hot same-chunk hit");
   cache.markDirtyOnce(0,0,primary);
  }
  check(world.chunkRequests==1,"hot path should only query once");
  check(primary.saves==1,"hot path marks dirty once");
  // 128-entry open addressing index: fill 96 entries, then the overflow
  // entry must still be remembered while the painter remains in that chunk.
  for(int i=1;i<=96;i++) {
   WorldChunk c=new WorldChunk();world.load(i,-i,c);
   check(cache.get(world,i,-i)==c,"cached chunk identity");
   cache.markDirtyOnce(i,-i,c);
  }
  int cachedRequests=world.chunkRequests;
  check(cache.get(world,0,0)==primary,"cache entry survives saturation");
  check(world.chunkRequests==cachedRequests,"cached first chunk without requery");
  cache.markDirtyOnce(0,0,primary);
  check(primary.saves==1,"original cached dirty mark survives saturation");
  WorldChunk overflow=new WorldChunk();world.load(200,-200,overflow);
  int before=world.chunkRequests;
  for(int i=0;i<5000;i++) {
   check(cache.get(world,200,-200)==overflow,"overflow hot chunk identity");
   cache.markDirtyOnce(200,-200,overflow);
  }
  check(world.chunkRequests==before+1,"hot overflow chunk read once");
  check(overflow.saves==1,"hot overflow chunk marked only once while hot");
  check(world.wrongGenerate==0,"no chunks generated");
  cache.clear();
  check(cache.get(world,0,0)==primary,"fresh batch reloads chunk");
  check(world.chunkRequests==before+2,"fresh batch invalidates old reference");
  cache.markDirtyOnce(0,0,primary);
  check(primary.saves==2,"new batch must re-mark chunk");
  cache.clear();world.unload(0,0);
  check(cache.get(world,0,0)==null,"unloaded chunk never returned after reset");
  check(world.wrongGenerate==0,"unloaded chunk never generated");
  System.out.println("HotChunkCacheTest passed");
 }
}''',
'ru/gravityforest/terrainmorph/DirectChunkWriterFastPathTest.java':'''package ru.gravityforest.terrainmorph;
import net.minecraft.block.BlockState;import net.minecraft.server.world.ServerWorld;import net.minecraft.util.math.BlockPos;import net.minecraft.world.chunk.WorldChunk;
public final class DirectChunkWriterFastPathTest{
 private static void check(boolean condition,String name){if(!condition)throw new AssertionError(name);}
 public static void main(String[] args){
  ServerWorld world=new ServerWorld();WorldChunk first=new WorldChunk(),second=new WorldChunk(),negative=new WorldChunk();
  world.load(0,0,first);world.load(2,-1,second);world.load(-1,0,negative);
  BlockState before=new BlockState("before",15,0,false,true,false),after=new BlockState("after",15,0,false,true,false),bright=new BlockState("bright",15,15,false,true,false);
  LoadedWorldChunkCache cache=new LoadedWorldChunkCache();
  // Normal public writer validates the old state and rejects conflicts.
  BlockPos pos=new BlockPos(1,65,1);first.seed(pos,before);
  check(!DirectChunkWriter.write(world,pos,after,before,cache),"conflict must fail");
  check(first.writes==0 && world.manager.updates==0,"conflict must not update");
  first.reads=0;
  check(cache.read(world,pos)==before,"loaded-chunk read must match authoritative state");
  check(DirectChunkWriter.writePreviouslyChecked(world,pos,before,after,cache),"prevalidated successful write");
  check(first.reads==1,"batch read only, no redundant post-write lookup");
  check(first.saves==1 && world.manager.updates==1,"persist and notify on success");
  BlockPos p2=new BlockPos(2,70,5);first.seed(p2,before);
  check(DirectChunkWriter.writePreviouslyChecked(world,p2,before,after,cache),"second write");
  check(world.chunkRequests==1,"same chunk must be looked up once");
  BlockPos p3=new BlockPos(32,70,-1);second.seed(p3,before);
  check(DirectChunkWriter.writePreviouslyChecked(world,p3,before,after,cache),"second chunk write");
  BlockPos p4=new BlockPos(3,80,1);first.seed(p4,before);
  check(DirectChunkWriter.writePreviouslyChecked(world,p4,before,after,cache),"reuse first chunk after second");
  check(world.chunkRequests==2,"alternating chunks must be cached");
  check(first.saves==1,"multiple edits in one chunk use one save mark per drain");
  check(world.manager.updates==4,"every changed block still notifies clients");
  BlockPos p5=new BlockPos(-1,70,0);negative.seed(p5,before);
  check(DirectChunkWriter.writePreviouslyChecked(world,p5,before,after,cache),"negative chunk");
  check(world.chunkRequests==3,"negative coords separate cache key");
  BlockPos bad=new BlockPos(4,70,4);first.seed(bad,before);
  check(!DirectChunkWriter.writePreviouslyChecked(world,bad,before,bright,cache),"light mismatch fallback");
  check(first.getBlockState(bad)==before,"rejected write must not mutate");
  BlockPos u=new BlockPos(80,66,80);
  check(!DirectChunkWriter.writePreviouslyChecked(world,u,before,after,cache),"unloaded chunk");
  check(world.wrongGenerate==0,"must not generate a chunk");
  cache.clear();
  BlockPos repeated=new BlockPos(-2,77,0);negative.seed(repeated,before);
  check(DirectChunkWriter.writePreviouslyChecked(world,repeated,before,after,cache),"reuse after cache clear");
  check(negative.saves==2,"save marking resets after cache clear");
  cache.clear();
  int requests=world.chunkRequests;
  world.unload(0,0);
  check(!DirectChunkWriter.writePreviouslyChecked(world,p2,before,after,cache),"unloaded chunk after cache clear");
  check(world.chunkRequests==requests,"unloaded chunk should not trigger getChunk");
  world.load(0,0,first);cache.clear();
  // The trusted section-batch entry skips a SECOND full-cube check, but
  // still confirms the write before notifying clients/history.
  cache.clear();
  BlockPos trusted=new BlockPos(6,90,6);first.seed(trusted,before);
  BlockState.cubeChecks=0;
  check(DirectChunkWriter.writeVerifiedFullCubes(world,trusted,before,after,cache),"trusted write");
  check(BlockState.cubeChecks==0,"trusted batch must not recheck shape");
  check(cache.sampledWrites()>0,"timing sampling must include first write");
  // This entry may only be called for a pair already certified by the memo;
  // it must not recheck per-state light/fluid attributes per voxel.
  BlockPos optimized=new BlockPos(7,91,6);first.seed(optimized,before);
  int reads=first.reads;
  check(DirectChunkWriter.writeVerifiedCompatiblePair(world,optimized,before,after,cache),"trusted pair write");
  check(first.reads==reads,"trusted pair must not perform a post-write read");
  check(cache.estimatedChunkWriteNanos()>=0 && cache.estimatedNotifyNanos()>=0,"timing nonnegative");
  first.ignoreWrites=true;
  int updates=world.manager.updates, saves=first.saves;
  check(!DirectChunkWriter.writePreviouslyChecked(world,bad,before,after,cache),"failed direct write must not report success");
  check(first.saves==saves && world.manager.updates==updates,"failed write must not save or notify");
  cache.clear();check(world.wrongGenerate==0,"no accidental generation");
  System.out.println("DirectChunkWriterFastPathTest passed");
 }
}''',
'ru/gravityforest/terrainmorph/HistoryTickReuseMockTest.java':'''package ru.gravityforest.terrainmorph;
import java.util.*;import java.lang.reflect.*;
import net.minecraft.block.BlockState;import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;import net.minecraft.world.chunk.WorldChunk;
public final class HistoryTickReuseMockTest {
 static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
 public static void main(String[] args) throws Exception {
  ServerWorld world=new ServerWorld();WorldChunk chunk=new WorldChunk();world.load(0,0,chunk);
  BlockState before=new BlockState("stone",15,0,false,true,false);
  BlockState after=new BlockState("andesite",15,0,false,true,false);
  List<TerrainEditHistory.Change> changes=new ArrayList<>();
  for(int y=60;y<78;y++)for(int x=0;x<16;x++)for(int z=0;z<16;z++){
   BlockPos pos=new BlockPos(x,y,z);chunk.seed(pos,after);
   changes.add(new TerrainEditHistory.Change(pos,before,after));
  }
  UUID id=UUID.randomUUID();ServerPlayerEntity player=new ServerPlayerEntity(id,world);
  MinecraftServer server=new MinecraftServer();server.getPlayerManager().add(player);
  TerrainEditHistory.commit(id,world.getRegistryKey(),changes,false);
  check(TerrainEditHistory.undo(player.getCommandSource())==1,"must be asynchronous");
  Field active=TerrainEditHistory.class.getDeclaredField("ACTIVE");active.setAccessible(true);
  Object task=((Map<?,?>)active.get(null)).get(id);
  check(task!=null,"active history task");
  Method process=TerrainEditHistory.class.getDeclaredMethod("processSlice",ServerWorld.class,task.getClass(),int.class,long.class);
  process.setAccessible(true);
  process.invoke(null,world,task,512,Long.MAX_VALUE);
  process.invoke(null,world,task,512,Long.MAX_VALUE);
  check(chunk.writes==1024,"two slices processed exactly");
  check(world.chunkRequests==1,"chunk lookup shared across slices within the tick");
  Field field=task.getClass().getDeclaredField("chunks");field.setAccessible(true);
  LoadedWorldChunkCache cache=(LoadedWorldChunkCache)field.get(task);
  cache.clear();
  process.invoke(null,world,task,512,Long.MAX_VALUE);
  check(world.chunkRequests==2,"new tick must revalidate the chunk");
  TerrainEditHistory.serverTick(server);
  Field hot=LoadedWorldChunkCache.class.getDeclaredField("hotChunk");hot.setAccessible(true);
  check(hot.get(cache)==null,"no WorldChunk pinned beyond the tick");
  check(world.wrongGenerate==0,"history never force-generates a chunk");
  TerrainEditHistory.clearPlayer(id);
  System.out.println("HistoryTickReuseMockTest passed");
 }
}'''
}
with tempfile.TemporaryDirectory() as root:
 root=Path(root)
 inputs=[]
 for name,contents in files.items():
  path=root/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_text(contents);inputs.append(str(path))
 inputs += [str(src/'DirectChunkWriter.java'),str(src/'LoadedWorldChunkCache.java'),str(src/'TerrainEditHistory.java'),str(src/'StrokeChanges.java'),str(src/'core/BoundedHistory.java'),str(src/'core/NeighborUpdatePolicy.java'),str(src/'core/HistoryBatchCursor.java'),str(src/'core/HistoryReplay.java'),str(src/'core/HistoryAction.java'),str(src/'core/HistoryRequestQueue.java'),str(src/'HistoryCommandController.java'),str(src/'core/CompactChangeLog.java'),str(src/'core/MutableChangeLog.java')]
 out=root/'out';out.mkdir()
 r=subprocess.run(['javac','-encoding','UTF-8','-d',str(out)]+inputs,capture_output=True,text=True)
 if r.returncode: raise RuntimeError('compilation failed:\n'+r.stderr)
 r=subprocess.run(['java','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.HotChunkCacheTest'],capture_output=True,text=True)
 if r.returncode: raise RuntimeError('hot cache test failed:\n'+r.stdout+'\n'+r.stderr)
 print(r.stdout.strip())
 r=subprocess.run(['java','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.DirectChunkWriterFastPathTest'],capture_output=True,text=True)
 if r.returncode: raise RuntimeError('runtime test failed:\n'+r.stdout+'\n'+r.stderr)
 print(r.stdout.strip())

 r=subprocess.run(['java','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.HistoryCachedReadsTest'],capture_output=True,text=True)
 if r.returncode: raise RuntimeError('history runtime test failed:\n'+r.stdout+'\n'+r.stderr)
 print(r.stdout.strip())

 r=subprocess.run(['java','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.HistoryAsyncMockTest'],capture_output=True,text=True)
 if r.returncode: raise RuntimeError('async history runtime test failed:\n'+r.stdout+'\n'+r.stderr)
 print(r.stdout.strip())

 r=subprocess.run(['java','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.CompactHistoryMockTest'],capture_output=True,text=True)
 if r.returncode: raise RuntimeError('compact history test failed:\n'+r.stdout+'\n'+r.stderr)
 print(r.stdout.strip())

 r=subprocess.run(['java','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.HistoryTickReuseMockTest'],capture_output=True,text=True)
 if r.returncode: raise RuntimeError('tick reuse mock test failed:\n'+r.stdout+'\n'+r.stderr)
 print(r.stdout.strip())

 r=subprocess.run(['java','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.HistoryCommandControllerMockTest'],capture_output=True,text=True)
 if r.returncode: raise RuntimeError('history controller mock failed:\n'+r.stdout+'\n'+r.stderr)
 print(r.stdout.strip())
