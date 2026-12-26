"""Compile real SurfaceSampler against minimal Minecraft API stubs and
compare sparse/full capture results over changing worlds and reused buffers."""
from pathlib import Path
import tempfile, subprocess, textwrap
src=Path(__file__).resolve().parents[1] / 'src/main/java/ru/gravityforest/terrainmorph'
files={
'net/minecraft/block/Block.java': '''package net.minecraft.block;public record Block(String id){}''',
'net/minecraft/fluid/FluidState.java': '''package net.minecraft.fluid;public record FluidState(boolean empty){public boolean isEmpty(){return empty;}}''',
'net/minecraft/block/BlockState.java': '''package net.minecraft.block;
import net.minecraft.fluid.FluidState;import net.minecraft.util.math.BlockPos;import net.minecraft.server.world.ServerWorld;
public final class BlockState{
 public final Block block;public final boolean cube,leaf,air;public static final BlockState AIR=new BlockState(new Block("air"),false,false,true);
 public static final BlockState STONE=new BlockState(new Block("stone"),true,false,false);
 public static final BlockState DIRT=new BlockState(new Block("dirt"),true,false,false);
 public static final BlockState LEAVES=new BlockState(new Block("leaves"),false,true,false);
 public static final BlockState OPEN=new BlockState(new Block("open"),false,false,false);
 public BlockState(Block b,boolean cube,boolean leaf,boolean air){block=b;this.cube=cube;this.leaf=leaf;this.air=air;}
 public boolean isFullCube(ServerWorld w,BlockPos p){return cube;}public boolean isIn(Object tag){return leaf;}
 public FluidState getFluidState(){return new FluidState(true);}public boolean hasBlockEntity(){return false;}
 public boolean isAir(){return air;}public Block getBlock(){return block;}
}''',
'net/minecraft/registry/tag/BlockTags.java': '''package net.minecraft.registry.tag;public final class BlockTags{public static final Object LEAVES=new Object();}''',
'net/minecraft/registry/Registries.java': '''package net.minecraft.registry;public final class Registries{}''',
'net/minecraft/util/math/Direction.java': '''package net.minecraft.util.math;
public enum Direction {DOWN(0,-1,0),UP(0,1,0),NORTH(0,0,-1),SOUTH(0,0,1),WEST(-1,0,0),EAST(1,0,0);
 public enum Axis{X,Y,Z}private final int x,y,z;Direction(int x,int y,int z){this.x=x;this.y=y;this.z=z;}
 public Axis getAxis(){return x!=0?Axis.X:y!=0?Axis.Y:Axis.Z;}public int getOffsetX(){return x;}
 public int getOffsetY(){return y;}public int getOffsetZ(){return z;}}''',
'net/minecraft/util/math/BlockPos.java': '''package net.minecraft.util.math;
public class BlockPos {protected int x,y,z;public BlockPos(int x,int y,int z){this.x=x;this.y=y;this.z=z;}
 public int getX(){return x;}public int getY(){return y;}public int getZ(){return z;}
 public BlockPos offset(Direction f){return offset(f,1);}public BlockPos offset(Direction f,int depth){return new BlockPos(x+f.getOffsetX()*depth,y+f.getOffsetY()*depth,z+f.getOffsetZ()*depth);}
 public long asLong(){return asLong(x,y,z);}public static long asLong(int x,int y,int z){return (((long)x&0x3ffffff)<<38)|(((long)z&0x3ffffff)<<12)|((long)y&4095);}
 public static class Mutable extends BlockPos{public Mutable(){super(0,0,0);}public Mutable set(int x,int y,int z){this.x=x;this.y=y;this.z=z;return this;}}
}''',
'net/minecraft/world/Heightmap.java': '''package net.minecraft.world;public final class Heightmap{public enum Type{MOTION_BLOCKING_NO_LEAVES}}''',
'net/minecraft/world/chunk/Chunk.java': '''package net.minecraft.world.chunk; public class Chunk{}''',
'net/minecraft/world/chunk/ChunkStatus.java': '''package net.minecraft.world.chunk;public final class ChunkStatus{public static final ChunkStatus FULL=new ChunkStatus();}''',
'net/minecraft/world/chunk/WorldChunk.java': '''package net.minecraft.world.chunk;
import net.minecraft.block.BlockState;import net.minecraft.util.math.BlockPos;import java.util.*;
public class WorldChunk extends Chunk{
 private final Map<Long,BlockState> cells=new HashMap<>();public long reads;
 public void markNeedsSaving(){}public void put(int x,int y,int z,BlockState s){cells.put(BlockPos.asLong(x,y,z),s);}
 public boolean flat;
 public BlockState getBlockState(BlockPos p){reads++;if(flat)return p.getY()>64?BlockState.AIR:BlockState.STONE;
  return cells.getOrDefault(p.asLong(),BlockState.STONE);}
}''',
'net/minecraft/server/world/ServerWorld.java': '''package net.minecraft.server.world;
import java.util.*;import net.minecraft.util.math.BlockPos;import net.minecraft.block.BlockState;import net.minecraft.world.Heightmap;import net.minecraft.world.chunk.*;
public final class ServerWorld{
 private final Map<Long,WorldChunk> chunks=new HashMap<>();public long reads,lookups,forced;
 private static long key(int cx,int cz){return ((long)cx<<32)|(cz&0xffffffffL);}
 public void load(int cx,int cz,WorldChunk chunk){chunks.put(key(cx,cz),chunk);}public boolean isChunkLoaded(int cx,int cz){return chunks.containsKey(key(cx,cz));}
 public Chunk getChunk(int cx,int cz,ChunkStatus status,boolean generate){lookups++;if(generate)forced++;return chunks.get(key(cx,cz));}
 public BlockState getBlockState(BlockPos pos){reads++;WorldChunk chunk=chunks.get(key(pos.getX()>>4,pos.getZ()>>4));if(chunk==null)throw new AssertionError("unloaded read");return chunk.getBlockState(pos);}
 public int getBottomY(){return -64;}public int getTopYInclusive(){return 319;}
 public int getTopY(Heightmap.Type t,int x,int z){return 66;}
}''',
'ru/gravityforest/terrainmorph/TerrainBrushSettings.java': '''package ru.gravityforest.terrainmorph;
import java.util.*;import ru.gravityforest.terrainmorph.core.RgbFilter;
public final class TerrainBrushSettings{
 public String sourceMask="all",source="all",studioTool="rgb_gaussian",brushShape="circle";
 public Set<String> sourceBlocks=new HashSet<>();public boolean heightMaskEnabled,internalBlocksInfluence;
 public int natureMinY=-64,natureMaxY=319,brushHeight=8,radius=8,maxSlope=5,depth=1;
 public int kernel=2,anchor=-1;public RgbFilter.Operation operation=RgbFilter.Operation.GAUSSIAN;
}''',
'ru/gravityforest/terrainmorph/BlockIdCache.java': '''package ru.gravityforest.terrainmorph;import net.minecraft.block.Block;public final class BlockIdCache{public static String id(Block b){return b.id();}}''',
'ru/gravityforest/terrainmorph/ColorCatalog.java': '''package ru.gravityforest.terrainmorph;
import net.minecraft.block.Block;import net.minecraft.util.math.Direction;
public final class ColorCatalog{public static boolean isNatural(Block b){return true;}
 public int color(Block b,Direction f){return b.id().hashCode()&0xffffff;}}''',
'ru/gravityforest/terrainmorph/MaterialCandidateSelector.java': '''package ru.gravityforest.terrainmorph;import net.minecraft.block.Block;public final class MaterialCandidateSelector{public static boolean isUnsafe(Block b){return false;}}''',
'ru/gravityforest/terrainmorph/SourceEligibilityMemo.java': '''package ru.gravityforest.terrainmorph;
import net.minecraft.block.BlockState;public final class SourceEligibilityMemo{public boolean allows(BlockState s,TerrainBrushSettings settings){return !s.isAir();}}''',
'ru/gravityforest/terrainmorph/core/NatureBrush.java': '''package ru.gravityforest.terrainmorph.core;public final class NatureBrush{public static boolean isNatureTool(String t){return false;}}''',
'ru/gravityforest/terrainmorph/core/RgbFilter.java': '''package ru.gravityforest.terrainmorph.core;
public final class RgbFilter{public enum Operation{OPEN,CLOSE,ERODE,DILATE,MEDIAN,MEAN,GAUSSIAN,BRIGHTEN,DARKEN,CONTRAST,SATURATE,DESATURATE}
 public record Grid(int[][] rgb,int[][] heights){public int height(){return rgb.length;}public int width(){return rgb[0].length;}}}''',
'ru/gravityforest/terrainmorph/core/MaskRules.java': '''package ru.gravityforest.terrainmorph.core;public final class MaskRules{public static boolean source(String m,String b){return true;}}''',
'ru/gravityforest/terrainmorph/core/PaintMask.java': '''package ru.gravityforest.terrainmorph.core;public final class PaintMask{public static final String ALL="all",SAME="same";}''',
'ru/gravityforest/terrainmorph/LayerCaptureMockTest.java': '''package ru.gravityforest.terrainmorph;
import java.util.*;import net.minecraft.block.*;import net.minecraft.util.math.*;import net.minecraft.server.world.ServerWorld;import net.minecraft.world.chunk.WorldChunk;
import ru.gravityforest.terrainmorph.core.*;
public final class LayerCaptureMockTest {
 static void check(boolean v,String s){if(!v)throw new AssertionError(s);}
 static void checkIndex(TerrainSnapshot snap){
  check(snap.paintOffsets()!=null,"layer must expose targets");
  int width=snap.grid().width(),seen=0,samples=0,previous=-1;
  for(int row=0;row<snap.grid().height();row++)for(int col=0;col<width;col++){
   if(snap.grid().rgb()[row][col]>=0)samples++;
   if(snap.positions()[row][col]!=null){
    int offset=row*width+col;
    check(seen<snap.paintCount(),"missing indexed target");
    check(snap.paintOffsets()[seen++]==offset,"indexed target not row-major");
    check(offset>previous,"duplicate indexed target");previous=offset;
   }
  }
  check(seen==snap.paintCount(),"target count mismatch");
  check(samples==snap.sampledCount(),"sample count mismatch");
  check(snap.sampleOffsets()!=null,"sample offsets unavailable");
  int sampleIndex=0;
  for(int row=0;row<snap.grid().height();row++)for(int col=0;col<width;col++){
   if(snap.grid().rgb()[row][col]<0)continue;
   check(sampleIndex<snap.sampledCount(),"missing sample index");
   check(snap.sampleOffsets()[sampleIndex++]==row*width+col,"sample index order");
  }
  check(sampleIndex==snap.sampledCount(),"sample offsets mismatch");
 }
 static void largeBrush(String shape){
  ServerWorld world=new ServerWorld();
  WorldChunk flat=new WorldChunk();flat.flat=true;
  for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)world.load(x,z,flat);
  TerrainBrushSettings s=new TerrainBrushSettings();
  s.radius=s.brushHeight=16;s.brushShape=shape;
  var stencil=BrushLayerStencil.cached(shape,16,16);
  var catalog=new ColorCatalog();
  var center=new BlockPos(0,64,0);
  var workspace=new SurfaceSampler.LayerWorkspace();
  workspace.retainChunksForPass=true;
  long[] times=new long[11];
  for(int pass=-10;pass<times.length;pass++){
   flat.reads=0;
   long start=System.nanoTime();
   for(int n=-16;n<=16;n++){
    var snap=SurfaceSampler.captureVolumeLayer(catalog,world,center,Direction.UP,n,stencil.layer(n),s,null,workspace);
    check(n==0?snap!=null && snap.paintCount()==stencil.layer(0).size():snap==null,"flat surface");
   }
   if(pass>=0)times[pass]=System.nanoTime()-start;
   workspace.clearPass();
  }
  Arrays.sort(times);
  check(flat.reads < (shape.equals("square")?45000:21500),"excessive normal-axis reads");
  check(world.forced==0,"generated a chunk");
  System.out.println(shape+" r16 flat capture: "+flat.reads+" reads, "+times[5]/1000+" us");
 }
 static void testInvalidation(){
  ServerWorld world=new ServerWorld();
  WorldChunk tile=new WorldChunk();world.load(0,0,tile);
  var ws=new SurfaceSampler.LayerWorkspace();ws.retainChunksForPass=true;
  var catalog=new ColorCatalog();
  var s=new TerrainBrushSettings();s.brushShape="square";s.radius=s.brushHeight=6;
  var stencil=BrushLayerStencil.cached("square",6,6);
  var center=new BlockPos(7,64,7);
  for(Direction f:Direction.values()){
   int x=7+f.getOffsetX(),y=64+f.getOffsetY(),z=7+f.getOffsetZ();
   var layer=stencil.layer(0);
   check(SurfaceSampler.captureVolumeLayer(catalog,world,center,f,0,layer,s,null,ws)==null,"buried layer");
   // A change during the tick boundary must be visible on the next pass.
   ws.clearPass();tile.put(x,y,z,BlockState.AIR);
   var snap=SurfaceSampler.captureVolumeLayer(catalog,world,center,f,0,layer,s,null,ws);
   check(snap!=null && snap.paintCount()==1,"stale at pass boundary "+f);
   // A live snapshot can lead to immediate edits in the very same pass.
   tile.put(x,y,z,BlockState.STONE);
   check(SurfaceSampler.captureVolumeLayer(catalog,world,center,f,0,layer,s,null,ws)==null,"stale after write "+f);
   ws.clearPass();
  }
 }
 public static void main(String[] args){
  testInvalidation();
  largeBrush("square");largeBrush("circle");
  var pool=new SurfaceSampler.LayerWorkspace();
  for(int side=1;side<=33;side+=2){
   var a=pool.prepare(side,true);
   a.touch(0,side-1);
   a.paintTarget(0,side-1);
   a.positions[0][side-1]=new BlockPos(4,5,6);
   a.states[0][side-1]=BlockState.STONE;
   a.matrices.rgb()[0][side-1]=123;
   a.matrices.samples()[0][side-1]=456;
   a.matrices.heights()[0][side-1]=67;
   pool.prepare(side==1?3:1,false);
   var b=pool.prepare(side,true);
   check(a==b,"lost buffers on width change");
   check(b.positions[0][side-1]==null && b.states[0][side-1]==null,"stale world data");
   check(b.matrices.rgb()[0][side-1]==-1 && b.matrices.samples()[0][side-1]==-1
         && b.matrices.heights()[0][side-1]==0,"stale matrix data");
  }
  check(pool.prepare(35,false)!=pool.prepare(35,false),"oversized buffer retained");
  Random random=new Random(202611105402L);ServerWorld world=new ServerWorld();
  ArrayList<WorldChunk> tiles=new ArrayList<>();
  for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++){
   WorldChunk chunk=new WorldChunk();world.load(cx,cz,chunk);tiles.add(chunk);
   for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++)for(int y=56;y<=72;y++){
    BlockState s= random.nextInt(100)<8?BlockState.AIR:random.nextInt(100)<10?BlockState.OPEN:
                  random.nextInt(100)<9?BlockState.LEAVES:random.nextBoolean()?BlockState.STONE:BlockState.DIRT;
    chunk.put(x,y,z,s);
   }
  }
  ColorCatalog catalog=new ColorCatalog();Direction[] faces=Direction.values();
  SurfaceSampler.LayerWorkspace original=new SurfaceSampler.LayerWorkspace(),optimized=new SurfaceSampler.LayerWorkspace();
  original.retainChunksForPass=optimized.retainChunksForPass=true;
  int matched=0, filtered=0; long densePaintChecks=0, indexedPaintChecks=0;
  for(int trial=0;trial<900;trial++){
   TerrainBrushSettings s=new TerrainBrushSettings();s.radius=2+random.nextInt(8);s.brushHeight=s.radius;
   s.brushShape=new String[]{"circle","square","oval","diamond"}[random.nextInt(4)];
   s.internalBlocksInfluence=random.nextBoolean();s.heightMaskEnabled=random.nextBoolean();
   s.natureMinY=57+random.nextInt(5);s.natureMaxY=66+random.nextInt(5);
   s.studioTool=new String[]{"harmony","rgb_gaussian","tonal_open","rgb_mean","material_median"}[random.nextInt(5)];
   s.kernel=1+random.nextInt(4);s.anchor=-1;
   Direction face=faces[random.nextInt(faces.length)];
   BlockPos center=new BlockPos(random.nextInt(34)-17,62+random.nextInt(6),random.nextInt(34)-17);
   int normal=random.nextInt(s.radius*2+1)-s.radius;
   BrushLayerStencil.Layer layer=BrushLayerStencil.cached(s.brushShape,s.radius,s.brushHeight).layer(normal);
   HashSet<Long> previouslyPainted=new HashSet<>();
   for(int packed:layer.packedUv()){
    int u=BrushLayerStencil.u(packed),v=BrushLayerStencil.v(packed);
    int x=center.getX(),y=center.getY(),z=center.getZ(),sign=face.getOffsetX()+face.getOffsetY()+face.getOffsetZ();
    switch(face.getAxis()) {case X->{x+=normal*sign;y+=v;z+=u;}
      case Y->{x+=u;y+=normal*sign;z+=v;}case Z->{x+=u;y+=v;z+=normal*sign;}}
    if(random.nextInt(100)<(trial%5==0?100:trial%3==0?25:90))
     previouslyPainted.add(BlockPos.asLong(x,y,z));
   }
   original=new SurfaceSampler.LayerWorkspace(); // Independent reference with fresh storage.
   original.alreadyPainted=optimized.alreadyPainted=previouslyPainted::contains;
   original.optimizeOverlapSamples=false;optimized.optimizeOverlapSamples=true;
   TerrainSnapshot a=SurfaceSampler.captureVolumeLayer(catalog,world,center,face,normal,layer,s,null,original);
   TerrainSnapshot b=SurfaceSampler.captureVolumeLayer(catalog,world,center,face,normal,layer,s,null,optimized);
   check((a==null)==(b==null),"missing layer "+trial);
   if(a!=null){
    checkIndex(a); checkIndex(b);
    densePaintChecks+=(long)b.grid().height()*b.grid().width();
    indexedPaintChecks+=b.paintCount();
    int halo=layer.halo(),side=halo*2+1;
    int influence=LayerSamplingPolicy.influenceRadius(s.studioTool,s.operation,s.kernel);
    for(int row=0;row<side;row++)for(int col=0;col<side;col++){
     BlockPos ap=a.positions()[row][col],bp=b.positions()[row][col];
     check((ap==null)==(bp==null),"paint target mismatch "+trial+" "+row+":"+col);
     if(ap==null)continue;
     check(ap.asLong()==bp.asLong(),"target coordinate mismatch");
     for(int yy=Math.max(0,row-Math.max(influence,0));yy<=Math.min(side-1,row+Math.max(influence,0));yy++)
     for(int xx=Math.max(0,col-Math.max(influence,0));xx<=Math.min(side-1,col+Math.max(influence,0));xx++){
      check(a.grid().rgb()[yy][xx]==b.grid().rgb()[yy][xx],"color neighborhood "+trial);
      check(a.samplingGrid().rgb()[yy][xx]==b.samplingGrid().rgb()[yy][xx],"inside sample neighborhood "+trial);
      check(a.states()[yy][xx]==b.states()[yy][xx],"state neighborhood "+trial);
      filtered++;
     }
     matched++;
    }
   }
   original.worldChunks.clear();optimized.worldChunks.clear();
   // Mutate the world between captures; LayerMatrixCache must not leak old states.
   if(trial%7==0){
    int cx=random.nextInt(5)-2,cz=random.nextInt(5)-2;
    WorldChunk tile=tiles.get((cx+2)*5+cz+2);
    int x=cx*16+random.nextInt(16),z=cz*16+random.nextInt(16),y=60+random.nextInt(11);
    tile.put(x,y,z,trial%2==0?BlockState.AIR:BlockState.DIRT);
   }
  }
  // The nature scanner prepares its grid lazily after finding its first
  // eligible surface. Its compact target list must be initialized there too.
  int natureLayers=0;
  for(int trial=0;trial<100;trial++){
   TerrainBrushSettings s=new TerrainBrushSettings();s.radius=3+random.nextInt(6);
   s.brushHeight=s.radius;s.brushShape="circle";s.studioTool="nature_moss";
   BlockPos center=new BlockPos(random.nextInt(20)-10,63,random.nextInt(20)-10);
   BrushLayerStencil.Layer layer=BrushLayerStencil.cached(s.brushShape,s.radius,s.brushHeight).layer(0);
   SurfaceSampler.LayerWorkspace workspace=new SurfaceSampler.LayerWorkspace();
   TerrainSnapshot nature=SurfaceSampler.captureVolumeLayer(catalog,world,center,Direction.UP,
      0,layer,s,new SectionVoxelVisitSet(),workspace);
   if(nature!=null){checkIndex(nature);natureLayers++;}
  }
  check(natureLayers>20,"nature paths were not exercised");
  // Compare the new nature preflight with an identical stencil with row masks
  // disabled. Both paths must mark precisely the same loaded/eligible voxels.
  int natureOverlap=0, natureTargets=0;
  SectionVoxelVisitSet visitedA=new SectionVoxelVisitSet(),visitedB=new SectionVoxelVisitSet();
  SurfaceSampler.LayerWorkspace natureA=new SurfaceSampler.LayerWorkspace(),natureB=new SurfaceSampler.LayerWorkspace();
  for(int trial=0;trial<600;trial++) {
   if(trial%25==0){visitedA.clear();visitedB.clear();}
   TerrainBrushSettings s=new TerrainBrushSettings();s.radius=5+random.nextInt(9);s.brushHeight=s.radius;
   s.brushShape=new String[]{"circle","square","oval","diamond"}[trial%4];s.studioTool="nature_moss";
   s.heightMaskEnabled=random.nextBoolean();s.natureMinY=57;s.natureMaxY=69;
   Direction face=faces[trial%6]; int sign=face.getOffsetX()+face.getOffsetY()+face.getOffsetZ();
   BlockPos center=new BlockPos(random.nextInt(22)-11,63,random.nextInt(22)-11);
   int normal=random.nextInt(s.radius*2+1)-s.radius;
   BrushLayerStencil.Layer layer=BrushLayerStencil.cached(s.brushShape,s.radius,s.brushHeight).layer(normal);
   BrushLayerStencil.Layer dense=new BrushLayerStencil.Layer(layer.halo(),layer.packedUv(),null);
   for(int packed:layer.packedUv()){
    int u=packed>>16,v=(short)packed,x=center.getX(),y=center.getY(),z=center.getZ();
    switch(face.getAxis()){case X->{x+=normal*sign;y+=v;z+=u;}case Y->{x+=u;y+=normal*sign;z+=v;}case Z->{x+=u;y+=v;z+=normal*sign;}}
    if(random.nextInt(100)<(trial%4==0?100:trial%4==1?90:25)){visitedA.add(x,y,z);visitedB.add(x,y,z);}
   }
   TerrainSnapshot a=SurfaceSampler.captureVolumeLayer(catalog,world,center,face,normal,dense,s,visitedA,natureA);
   TerrainSnapshot b=SurfaceSampler.captureVolumeLayer(catalog,world,center,face,normal,layer,s,visitedB,natureB);
   check((a==null)==(b==null),"nature null parity "+trial);
   check(visitedA.size()==visitedB.size(),"nature visited size "+trial);
   for(int packed:layer.packedUv()){
    int u=packed>>16,v=(short)packed,x=center.getX(),y=center.getY(),z=center.getZ();
    switch(face.getAxis()){case X->{x+=normal*sign;y+=v;z+=u;}case Y->{x+=u;y+=normal*sign;z+=v;}case Z->{x+=u;y+=v;z+=normal*sign;}}
    check(visitedA.contains(x,y,z)==visitedB.contains(x,y,z),"nature visited parity "+trial);
   }
   if(a!=null){checkIndex(a);checkIndex(b);check(a.paintCount()==b.paintCount(),"nature count parity");
    for(int i=0;i<a.paintCount();i++){int offset=a.paintOffsets()[i],width=a.grid().width(),row=offset/width,col=offset%width;
     check(offset==b.paintOffsets()[i],"nature order");
     check(a.positions()[row][col].asLong()==b.positions()[row][col].asLong(),"nature pos");
     check(a.states()[row][col]==b.states()[row][col],"nature state");natureTargets++;
    }
   }
   natureOverlap++;
  }
  System.out.println("Nature overlap parity: "+natureOverlap+" layers, "+natureTargets+" ordered targets");
  check(world.forced==0,"no forced chunk generation");
  System.out.println("LayerCaptureMockTest passed: 900 world captures, "+matched+" exact targets, "+filtered+" neighborhood comparisons; final paint scan "+densePaintChecks+" -> "+indexedPaintChecks+" cells; "+natureLayers+" nature layers");
 }
}'''
}
actual=[
'SurfaceSampler.java','TerrainSnapshot.java','LoadedWorldChunkCache.java',
'LayerNeighborVisibilityCache.java','SurfaceExposure.java',
'core/LayerCapturePlan.java','core/LayerPaintCoverage.java','core/LayerSamplingPolicy.java',
'core/LayerMatrixCache.java','core/BrushPlane.java','core/BrushFootprint.java',
'core/BrushVolume.java','core/BrushLayerStencil.java','core/HeightRangeMask.java',
'core/SectionVoxelVisitSet.java','core/ChunkSectionBatch.java','core/SingleBrushLayerPlan.java',
'core/MaterialVoteHistogram.java','core/SurfaceSamplePolicy.java',
'core/SourceBlockMask.java','core/ChunkReadCache.java','core/LoadedChunkNeighbor.java'
]
with tempfile.TemporaryDirectory() as tmp:
 root=Path(tmp); paths=[]
 for name,contents in files.items():
  p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(textwrap.dedent(contents));paths.append(str(p))
 paths += [str(src/name) for name in actual]
 out=root/'build';out.mkdir()
 c=subprocess.run(['javac','-encoding','UTF-8','-d',str(out)]+paths,capture_output=True,text=True)
 if c.returncode:raise RuntimeError('mock compilation failed:\n'+c.stderr)
 r=subprocess.run(['java','-Xmx1024m','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.LayerCaptureMockTest'],capture_output=True,text=True)
 if r.returncode:raise RuntimeError('integration parity failed:\n'+r.stdout+r.stderr)
 print(r.stdout.strip())
