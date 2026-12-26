from pathlib import Path
import tempfile, subprocess, textwrap
src=Path(__file__).resolve().parents[1] / 'src/main/java/ru/gravityforest/terrainmorph'
files={
'net/minecraft/util/math/BlockPos.java': '''package net.minecraft.util.math;
public class BlockPos {
 protected int x,y,z; public BlockPos(int x,int y,int z){this.x=x;this.y=y;this.z=z;}
 public int getX(){return x;} public int getY(){return y;} public int getZ(){return z;}
 public static long asLong(int x,int y,int z){return (((long)x&0x3ffffff)<<38)|(((long)z&0x3ffffff)<<12)|((long)y&4095);}
 public static class Mutable extends BlockPos {public Mutable(){super(0,0,0);} public Mutable set(int x,int y,int z){this.x=x;this.y=y;this.z=z;return this;}}
}''',
'net/minecraft/util/math/Direction.java': '''package net.minecraft.util.math;
public enum Direction { DOWN(0,-1,0),UP(0,1,0),NORTH(0,0,-1),SOUTH(0,0,1),WEST(-1,0,0),EAST(1,0,0);
 public enum Axis { X,Y,Z }
 private final int x,y,z; Direction(int x,int y,int z){this.x=x;this.y=y;this.z=z;}
 public Axis getAxis(){return x!=0?Axis.X:y!=0?Axis.Y:Axis.Z;}
 public int getOffsetX(){return x;}public int getOffsetY(){return y;}public int getOffsetZ(){return z;}
}''',
'net/minecraft/block/BlockState.java': '''package net.minecraft.block;
public final class BlockState { public static final BlockState AIR = new BlockState(true,false);public static final BlockState SOLID=new BlockState(false,false);public static final BlockState OPEN=new BlockState(false,true);
 private final boolean air,open;public BlockState(boolean air,boolean open){this.air=air;this.open=open;} public boolean isAir(){return air;}public boolean open(){return open;}}
''',
'net/minecraft/world/chunk/Chunk.java':'''package net.minecraft.world.chunk; public class Chunk{}''',
'net/minecraft/world/chunk/ChunkStatus.java':'''package net.minecraft.world.chunk;public final class ChunkStatus {public static final ChunkStatus FULL=new ChunkStatus();}''',
'net/minecraft/world/chunk/WorldChunk.java':'''package net.minecraft.world.chunk;
import net.minecraft.block.BlockState;import net.minecraft.util.math.BlockPos;import java.util.*;
public class WorldChunk extends Chunk {private final Map<Long,BlockState> states=new HashMap<>();public int reads;
 public void markNeedsSaving(){}
 public static long key(int x,int y,int z){return (((long)x&0x3ffffff)<<38)|(((long)z&0x3ffffff)<<12)|((long)y&4095);}
 public void put(int x,int y,int z,BlockState value){states.put(key(x,y,z),value);}public BlockState getBlockState(BlockPos pos){reads++;return states.getOrDefault(key(pos.getX(),pos.getY(),pos.getZ()),BlockState.SOLID);}}
''',
'net/minecraft/server/world/ServerWorld.java':'''package net.minecraft.server.world;
import java.util.*;import net.minecraft.block.BlockState;import net.minecraft.world.chunk.*;import net.minecraft.util.math.BlockPos;
public final class ServerWorld {private final Map<Long,WorldChunk> loaded=new HashMap<>();public int lookups,worldReads,loadedChecks,forced;
 private static long key(int cx,int cz){return ((long)cx<<32)|(cz&0xffffffffL);}
 public void load(int cx,int cz,WorldChunk chunk){loaded.put(key(cx,cz),chunk);}public void unload(int cx,int cz){loaded.remove(key(cx,cz));}
 public boolean isChunkLoaded(int cx,int cz){loadedChecks++;return loaded.containsKey(key(cx,cz));}
 public Chunk getChunk(int cx,int cz,ChunkStatus status,boolean generate){lookups++;if(generate)forced++;return loaded.get(key(cx,cz));}
 public BlockState getBlockState(BlockPos pos){worldReads++;WorldChunk chunk=loaded.get(key(pos.getX()>>4,pos.getZ()>>4));if(chunk==null)throw new AssertionError("Unloaded chunk read");return chunk.getBlockState(pos);}
}''',
'ru/gravityforest/terrainmorph/SurfaceSampler.java':'''package ru.gravityforest.terrainmorph;
import net.minecraft.block.BlockState;import net.minecraft.server.world.ServerWorld;import net.minecraft.util.math.BlockPos;
final class SurfaceSampler{static boolean openBrushNeighbor(ServerWorld world,BlockPos pos,BlockState state){return state.open();}}''',
'ru/gravityforest/terrainmorph/SurfaceExposureCacheMockTest.java':'''package ru.gravityforest.terrainmorph;
import java.util.*;import net.minecraft.server.world.ServerWorld;import net.minecraft.world.chunk.WorldChunk;import net.minecraft.block.BlockState;import net.minecraft.util.math.*;import ru.gravityforest.terrainmorph.core.*;
public final class SurfaceExposureCacheMockTest{
 private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);}
 public static void main(String[] args){
  ServerWorld world=new ServerWorld();Random random=new Random(12345);
  for(int cx=-2;cx<=2;cx++) for(int cz=-2;cz<=2;cz++){
   WorldChunk chunk=new WorldChunk();world.load(cx,cz,chunk);
   for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++)for(int y=62;y<68;y++){
    int key=Math.floorMod(31*x+17*z+3*y,13);chunk.put(x,y,z,key==0?BlockState.AIR:key==1?BlockState.OPEN:BlockState.SOLID);
   }
  }
  ChunkReadCache boolCache=new ChunkReadCache();LoadedWorldChunkCache cache=new LoadedWorldChunkCache();
  BlockPos.Mutable probe=new BlockPos.Mutable();
  int trials=4000;
  for(int i=0;i<trials;i++){
   int x=random.nextInt(74)-37,z=random.nextInt(74)-37,y=62+random.nextInt(6);
   boolean oldValue=oldCheck(world,x,y,z,61,68,probe,boolCache);
   boolean cachedValue=SurfaceExposure.isExposed(world,x,y,z,61,68,probe,Direction.UP,cache);
   check(oldValue==cachedValue,"mismatch at "+x+","+y+","+z);
  }
  check(world.forced==0,"forced chunk generation");check(world.lookups<=25,"expected <=25 loaded-chunk lookups per 4000 samples, got "+world.lookups);
  // Two consecutive paint layers in one synchronous scheduler pass should
  // reuse the resolved chunk. Clearing at the end of the pass releases it.
  cache.clear();
  int firstPass=world.lookups;
  for(int layer=0;layer<40;layer++)
   check(cache.read(world,new BlockPos(1,64,1))!=null,"loaded layer read");
  check(world.lookups==firstPass+1,"40 layers must resolve the same chunk once");
  cache.clear();
  check(cache.read(world,new BlockPos(1,64,1))!=null,"new scheduler pass read");
  check(world.lookups==firstPass+2,"next scheduler pass must revalidate the chunk");
  int before=world.lookups;cache.clear();world.unload(0,0);
  check(cache.read(world,new BlockPos(1,64,1))==null,"unloaded read after clear");
  check(world.lookups==before,"unloaded chunk must not request chunk");
  check(world.forced==0,"no chunk generation");
  testLayerCache();
  testSameLayerWriteInvalidation();
  testRandomLayerParity();
  testCenterStateReuse();
  System.out.println("SurfaceExposureCacheMockTest PASS; "+trials+" equal samples, "+before+" chunk lookups");
 }
 static void testLayerCache(){
  ServerWorld world=new ServerWorld(); WorldChunk chunk=new WorldChunk();world.load(0,0,chunk);
  BlockPos.Mutable center=new BlockPos.Mutable();BlockPos.Mutable neighbor=new BlockPos.Mutable();
  for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int y=63;y<=65;y++)
   chunk.put(x,y,z,BlockState.SOLID);
  LoadedWorldChunkCache chunks=new LoadedWorldChunkCache();
  LayerNeighborVisibilityCache layer=new LayerNeighborVisibilityCache();layer.reset();
  center.set(6,64,7);
  int start=chunk.reads;
  for(int i=0;i<100;i++)check(!layer.open(world,center,chunks),"repeated closed neighbor");
  check(chunk.reads==start+1,"same neighbor should be read once per layer");
  // Cached collision shapes must be invalidated after the world is edited.
  chunk.put(6,64,7,BlockState.AIR);
  check(!layer.open(world,center,chunks),"stable in one layer");
  layer.reset();
  check(layer.open(world,center,chunks),"new layer must see updated neighbor");
  // Missing chunks must never generate, and missing results are cached.
  center.set(32,64,7);int missed=world.loadedChecks;
  for(int i=0;i<100;i++)check(!layer.open(world,center,chunks),"unloaded is closed");
  check(world.loadedChecks==missed+1,"unloaded lookup once");
  check(world.forced==0,"never generate chunks");
  chunks.clear();layer.reset();chunk.put(6,64,7,BlockState.SOLID);
  // Compare original and cached predicates over the same buried slice.
  int referenceReads=chunk.reads;
  for(int x=1;x<=14;x++)for(int z=1;z<=14;z++) {
   center.set(x,64,z);
   check(chunks.read(world,center)==BlockState.SOLID,"reference block state");
   check(!SurfaceExposure.isExposed(world,x,64,z,62,66,neighbor,Direction.UP,chunks),"reference solid interior");
  }
  int oldReads=chunk.reads-referenceReads;
  layer.reset();int cachedStart=chunk.reads;
  for(int x=1;x<=14;x++)for(int z=1;z<=14;z++) {
   center.set(x,64,z);
   check(chunks.read(world,center)==BlockState.SOLID,"cached block state");
   check(!SurfaceExposure.isExposed(world,x,64,z,62,66,neighbor,Direction.UP,chunks,layer),"cached solid interior");
  }
  int cachedReads=chunk.reads-cachedStart;
  check(cachedReads*10<oldReads*7,"expected fewer reads: "+cachedReads+" vs "+oldReads);
  // Open-face fast path should not pay for caching at all: above each column
  // is air, so every exposure test returns on its first (normal) face.
  for(int x=0;x<16;x++)for(int z=0;z<16;z++)chunk.put(x,65,z,BlockState.AIR);
  layer.reset();int openReference=chunk.reads;
  for(int x=1;x<=14;x++)for(int z=1;z<=14;z++)
   check(SurfaceExposure.isExposed(world,x,64,z,62,66,neighbor,Direction.UP,chunks),"reference open");
  int openOld=chunk.reads-openReference;
  layer.reset();int openCachedStart=chunk.reads;
  for(int x=1;x<=14;x++)for(int z=1;z<=14;z++)
   check(SurfaceExposure.isExposed(world,x,64,z,62,66,neighbor,Direction.UP,chunks,layer),"cached open");
  check(chunk.reads-openCachedStart==openOld,"open face must use the direct one-read fast path");
  // Next layer may see a chunk which was previously unloaded.
  WorldChunk second=new WorldChunk(); world.load(2,0,second);
  chunks.clear();layer.reset();
  check(!layer.open(world,center.set(32,64,7),chunks),"newly loaded solid chunk");
  System.out.println("LayerNeighborVisibilityCache: "+oldReads+" -> "+cachedReads+" reads in buried 14x14 layer; open path unchanged");
 }
 static void testSameLayerWriteInvalidation(){
  ServerWorld world=new ServerWorld();WorldChunk chunk=new WorldChunk();world.load(0,0,chunk);
  for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int y=63;y<=65;y++)
   chunk.put(x,y,z,BlockState.SOLID);
  LoadedWorldChunkCache chunks=new LoadedWorldChunkCache();
  LayerNeighborVisibilityCache layer=new LayerNeighborVisibilityCache();
  BlockPos.Mutable neighbor=new BlockPos.Mutable();layer.reset();
  check(!SurfaceExposure.isExposed(world,6,64,7,63,65,neighbor,Direction.UP,chunks,layer),"closed before write");
  // Simulate a non-batched edit in the same layer, not a new capture.
  chunk.put(7,64,7,BlockState.AIR);
  check(!SurfaceExposure.isExposed(world,6,64,7,63,65,neighbor,Direction.UP,chunks,layer),"cached until explicit invalidation");
  layer.reset();
  check(SurfaceExposure.isExposed(world,6,64,7,63,65,neighbor,Direction.UP,chunks,layer),"write invalidation must see exposed face");
  chunk.put(7,64,7,BlockState.SOLID);
  layer.reset();
  check(!SurfaceExposure.isExposed(world,6,64,7,63,65,neighbor,Direction.UP,chunks,layer),"refilled block must close face");
  check(world.forced==0,"single-brush visibility never loads chunks");
 }
 static void testCenterStateReuse(){
  ServerWorld world=new ServerWorld();WorldChunk chunk=new WorldChunk();world.load(0,0,chunk);
  for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int y=63;y<=65;y++)
   chunk.put(x,y,z,BlockState.SOLID);
  LoadedWorldChunkCache chunks=new LoadedWorldChunkCache();
  LayerNeighborVisibilityCache layer=new LayerNeighborVisibilityCache();
  BlockPos.Mutable center=new BlockPos.Mutable(),neighbor=new BlockPos.Mutable();
  // The old scan reads the main voxel even when lateral visibility probes
  // have already fetched its state. The new scan reuses those observations.
  layer.reset();long referenceStart=chunk.reads;
  for(int x=1;x<=14;x++)for(int z=1;z<=14;z++){
   center.set(x,64,z);
   check(chunks.read(world,center)==BlockState.SOLID,"old center");
   check(!SurfaceExposure.isExposed(world,x,64,z,63,65,neighbor,Direction.UP,chunks,layer),"old buried");
  }
  long oldReads=chunk.reads-referenceStart;
  chunks.clear();layer.reset();long optimizedStart=chunk.reads;
  for(int x=1;x<=14;x++)for(int z=1;z<=14;z++){
   center.set(x,64,z);
   check(layer.readCenter(world,center,chunks)==BlockState.SOLID,"new center");
   check(!SurfaceExposure.isExposed(world,x,64,z,63,65,neighbor,Direction.UP,chunks,layer),"new buried");
  }
  long newReads=chunk.reads-optimizedStart;
  check(newReads<oldReads,"center cache must reduce reads: "+newReads+" vs "+oldReads);
  check(newReads*10<oldReads*9,"center cache should save noticeable reads: "+newReads+" vs "+oldReads);
  center.set(7,64,8);
  // A cached observation belongs ONLY to this one capture layer.
  chunk.put(7,64,8,BlockState.AIR);
  check(layer.readCenter(world,center,chunks)==BlockState.SOLID,"same layer retains stable observation");
  layer.reset();check(layer.readCenter(world,center,chunks)==BlockState.AIR,"reset invalidates prior layer");
  // With every top face exposed there are no lateral observations to reuse,
  // and checking the center must cost exactly one direct chunk read.
  for(int x=0;x<16;x++)for(int z=0;z<16;z++)chunk.put(x,65,z,BlockState.AIR);
  chunks.clear();layer.reset();long before=chunk.reads;
  for(int x=1;x<=14;x++)for(int z=1;z<=14;z++){
   center.set(x,64,z);
   check(layer.readCenter(world,center,chunks)!=null,"open center");
   check(SurfaceExposure.isExposed(world,x,64,z,63,65,neighbor,Direction.UP,chunks,layer),"exposed top");
  }
  check(chunk.reads-before==2*14*14,"open scan must stay one center read + one face read");
  System.out.println("Center read reuse: "+oldReads+" -> "+newReads+" chunk state reads on buried plane; open plane unchanged");
 }
 static void testRandomLayerParity(){
  ServerWorld world=new ServerWorld();Random random=new Random(7250);
  for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
   if((cx+cz)%4==0)continue; // Partially unloaded area
   WorldChunk chunk=new WorldChunk();world.load(cx,cz,chunk);
   for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++)for(int y=63;y<=67;y++){
    int roll=random.nextInt(8);
    chunk.put(x,y,z,roll==0?BlockState.AIR:roll<=2?BlockState.OPEN:BlockState.SOLID);
   }
  }
  LoadedWorldChunkCache chunks=new LoadedWorldChunkCache();
  LayerNeighborVisibilityCache layer=new LayerNeighborVisibilityCache();
  BlockPos.Mutable cursor=new BlockPos.Mutable();Direction[] faces=Direction.values();
  LayerNeighborVisibilityCache volume=new LayerNeighborVisibilityCache();
  for(int batch=0;batch<10;batch++){
   volume.reset();
   volume.beginLayer(batch%3,true);
   chunks.clear();layer.reset();
   for(int i=0;i<1600;i++){
    int x=random.nextInt(68)-34,z=random.nextInt(68)-34,y=62+random.nextInt(7);
    Direction face=faces[random.nextInt(faces.length)];
    boolean before=SurfaceExposure.isExposed(world,x,y,z,62,68,cursor,face,chunks);
    boolean cached=SurfaceExposure.isExposed(world,x,y,z,62,68,cursor,face,chunks,layer);
    boolean rolling=SurfaceExposure.isExposed(world,x,y,z,62,68,cursor,face,chunks,volume);
    check(before==rolling,"volume parity batch="+batch+" at "+x+","+y+","+z+" "+face);
    check(before==cached,"random parity batch="+batch+" at "+x+","+y+","+z+" "+face);
    cursor.set(x,y,z);
    check(chunks.read(world,cursor)==volume.readCenter(world,cursor,chunks),"volume center");
    // Reuse must return exactly the same state, including null for unloaded
    // chunks. It must never create or load a missing chunk.
    check(chunks.read(world,cursor)==layer.readCenter(world,cursor,chunks),
      "cached center parity batch="+batch+" at "+x+","+y+","+z);
   }
   // Each new capture may see a newly changed state, without stale results.
   WorldChunk tile=new WorldChunk();world.load(0,0,tile);
   tile.put(0,64,0,batch%2==0?BlockState.OPEN:BlockState.SOLID);
  }
  check(world.forced==0,"random parity must not generate chunks");
  System.out.println("Layer visibility parity: 16000 random checks in six face directions");
 }
 static boolean oldCheck(ServerWorld world,int x,int y,int z,int minY,int maxY,BlockPos.Mutable pos,ChunkReadCache unused){
  for(Direction d:Direction.values()){
   int nx=x+d.getOffsetX(),ny=y+d.getOffsetY(),nz=z+d.getOffsetZ();
   if(ny<minY||ny>maxY)continue;
   if(!world.isChunkLoaded(nx>>4,nz>>4))continue;
   pos.set(nx,ny,nz);BlockState state=world.getBlockState(pos);
   if(state.isAir()||SurfaceSampler.openBrushNeighbor(world,pos,state))return true;
  }
  return false;
 }
}'''
}
with tempfile.TemporaryDirectory() as tmp:
 root=Path(tmp);paths=[]
 for name,content in files.items():
  f=root/name;f.parent.mkdir(parents=True,exist_ok=True);f.write_text(textwrap.dedent(content));paths.append(str(f))
 paths += [str(src/'LoadedWorldChunkCache.java'),str(src/'LayerNeighborVisibilityCache.java'),str(src/'SurfaceExposure.java'),str(src/'core/ChunkReadCache.java'),str(src/'core/LoadedChunkNeighbor.java')]
 out=root/'build';out.mkdir()
 r=subprocess.run(['javac','-encoding','UTF-8','-d',str(out)]+paths,capture_output=True,text=True)
 if r.returncode: raise RuntimeError('mock compile error:\n'+r.stderr)
 r=subprocess.run(['java','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.SurfaceExposureCacheMockTest'],capture_output=True,text=True)
 if r.returncode: raise RuntimeError('mock test error:\n'+r.stdout+r.stderr)
 print(r.stdout.strip())
