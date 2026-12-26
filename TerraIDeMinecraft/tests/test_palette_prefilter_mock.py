"""Real selection policy and Lab distance: cold search vs stroke-local prefilter."""
from pathlib import Path
import subprocess, tempfile
ROOT=Path(__file__).resolve().parents[1]
SOURCE=ROOT/'src/main/java/ru/gravityforest/terrainmorph'
STUBS={
'net/minecraft/block/Block.java':'''package net.minecraft.block;
public class Block {public final String id;public Block(String s){id=s;}
 public BlockState getDefaultState(){return new BlockState(this);}}''',
'net/minecraft/block/BlockState.java':'''package net.minecraft.block;
import net.minecraft.util.math.BlockPos;import net.minecraft.server.world.ServerWorld;
public class BlockState{private final Block b;public BlockState(Block b){this.b=b;}
 public boolean hasBlockEntity(){return false;}public net.minecraft.fluid.FluidState getFluidState(){return new net.minecraft.fluid.FluidState();}
 public boolean isFullCube(ServerWorld w,BlockPos p){return true;}}''',
'net/minecraft/block/Blocks.java':'''package net.minecraft.block;
public class Blocks{public static final Block AIR=new Block("minecraft:air"),CAVE_AIR=new Block("minecraft:cave_air"),
VOID_AIR=new Block("minecraft:void_air"),BEDROCK=new Block("minecraft:bedrock"),BARRIER=new Block("minecraft:barrier");}''',
'net/minecraft/fluid/FluidState.java':'''package net.minecraft.fluid;public class FluidState{public boolean isEmpty(){return true;}}''',
'net/minecraft/util/math/BlockPos.java':'''package net.minecraft.util.math;public class BlockPos{public static final BlockPos ORIGIN=new BlockPos();}''',
'net/minecraft/util/math/Direction.java':'''package net.minecraft.util.math;public enum Direction{UP}''',
'net/minecraft/server/world/ServerWorld.java':'''package net.minecraft.server.world;public class ServerWorld{}''',
'net/minecraft/registry/Registries.java':'''package net.minecraft.registry;
import net.minecraft.block.Block;
public class Registries{public static final Registry BLOCK=new Registry();public static final class Registry{
 public Id getId(Block block){return new Id(block.id);} }
 public record Id(String value){public String getPath(){return value.substring(value.indexOf(':')+1);}
 public String toString(){return value;}}
}''',
'ru/gravityforest/terrainmorph/ColorCatalog.java':'''package ru.gravityforest.terrainmorph;
import net.minecraft.block.Block;import net.minecraft.util.math.Direction;import java.util.List;
public class ColorCatalog{public record Entry(Block block,String id){}
 public List<Entry> entries(){return List.of();}public static boolean isNatural(Block b){return true;}
 public static boolean isDefaultSafe(Block b){return true;}public int color(Block b,Direction face){return 0x334455;}}''',
'ru/gravityforest/terrainmorph/TerrainBrushSettings.java':'''package ru.gravityforest.terrainmorph;
import net.minecraft.block.Block;import java.util.Set;
public class TerrainBrushSettings{public String studioTool="tone",mode="natural",targetMask="all";
 public Set<String> targetBlocks=Set.of();public Set<Block> custom=Set.of();}''',
'ru/gravityforest/terrainmorph/core/MaterialFamily.java':'''package ru.gravityforest.terrainmorph.core;
public class MaterialFamily{public static String of(String id){return id.contains("stone")?"rock":"other";}}''',
'ru/gravityforest/terrainmorph/core/TonalSteps.java':'''package ru.gravityforest.terrainmorph.core;
public class TonalSteps{public static int next(int rgb,int[] colors,boolean down){return -1;}}''',
'ru/gravityforest/terrainmorph/core/ChromaSteps.java':'''package ru.gravityforest.terrainmorph.core;
public class ChromaSteps{public static int next(int rgb,int[] colors,boolean up){return -1;}}''',
'ru/gravityforest/terrainmorph/core/PaintMask.java':'''package ru.gravityforest.terrainmorph.core;
public class PaintMask{public static final String SAME="same",ALL="all",CUSTOM="custom";}''',
'ru/gravityforest/terrainmorph/core/MaskRules.java':'''package ru.gravityforest.terrainmorph.core;
public class MaskRules{public static boolean source(String mask,String target){return true;}}''',
'ru/gravityforest/terrainmorph/core/ToolMaterialPolicy.java':'''package ru.gravityforest.terrainmorph.core;
import java.util.Set;
public class ToolMaterialPolicy{public static boolean allows(String tool,String mask,Set<String> allowed,
 String original,String target){return (!mask.equals("custom")||allowed.contains(target))
 && (!mask.equals("same")||((original.hashCode()^target.hashCode())&3)!=0);}}''',
'ru/gravityforest/terrainmorph/core/TerrainTransitionPolicy.java':'''package ru.gravityforest.terrainmorph.core;
public class TerrainTransitionPolicy{
 public static boolean automaticCompatible(String original,String target){return ((original.hashCode()^target.hashCode())&7)!=0;}
 public static boolean allowsAutomaticClay(String original,String target,boolean explicit){return explicit||!target.contains("clay")||original.contains("clay");}}''',
'ru/gravityforest/terrainmorph/PalettePrefilterMockTest.java':'''package ru.gravityforest.terrainmorph;
import java.util.*;import net.minecraft.block.Block;import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.RgbLabMemo;
public final class PalettePrefilterMockTest{
 public static void main(String[] args){Random r=new Random(202611110756L);
 String[] modes={"custom","natural","safe"},tools={"tone","rgb_gaussian","harmony","rgb_contrast","tonal_median","temperature"};
 String[] masks={"all","same","custom"};int checks=0;
 RgbLabMemo labMemo = new RgbLabMemo();
 for(int trial=0;trial<2500;trial++){
  TerrainBrushSettings settings=new TerrainBrushSettings();settings.studioTool=tools[r.nextInt(tools.length)];
  settings.mode=modes[r.nextInt(modes.length)];settings.targetMask=masks[r.nextInt(masks.length)];
  ArrayList<MaterialCandidate> palette=new ArrayList<>();Set<String> allowed=new HashSet<>();
  int size=12+r.nextInt(80);for(int i=0;i<size;i++){
   String id="minecraft:"+i+(i%6==0?"_clay":i%3==0?"_stone":"_soil");
   if(r.nextBoolean())allowed.add(id);
   int rgb=r.nextInt(0x1000000);palette.add(new MaterialCandidate(new Block(id),rgb,
            ColorScience.toLab(rgb),"fam",id));
  }
  settings.targetBlocks=allowed;
  Block source=palette.get(r.nextInt(size)).block();
  List<MaterialCandidate> eligible=MaterialCandidateSelector.eligibleCandidates(source,settings,palette);
  for(int k=0;k<32;k++){
   int target=r.nextInt(0x1000000);
   MaterialCandidate a=MaterialCandidateSelector.nearestCandidate(target,source,settings,palette);
   MaterialCandidate b=MaterialCandidateSelector.nearestEligible(target,source,eligible);
   MaterialCandidate c=MaterialCandidateSelector.nearestEligible(target,source,eligible,labMemo);
   if(a!=b || a!=c)throw new AssertionError("selection changed trial="+trial+" target="+k);
   checks++;
  }
 }
 System.out.println("PalettePrefilterMockTest passed: "+checks+" identical material choices");
 }
}'''
}
ACTUAL=[SOURCE/'MaterialCandidateSelector.java',SOURCE/'MaterialCandidate.java',SOURCE/'BlockIdCache.java',
 SOURCE/'core/PreparedColorSteps.java',SOURCE/'core/ColorScience.java',SOURCE/'core/ColorCandidateDistance.java',
 SOURCE/'core/RgbLabMemo.java']
with tempfile.TemporaryDirectory() as directory:
    root=Path(directory)
    for path,source in STUBS.items():
        file=root/path;file.parent.mkdir(parents=True,exist_ok=True);file.write_text(source)
    output=root/'out';output.mkdir()
    sources=[str(p) for p in root.rglob('*.java')]+[str(p) for p in ACTUAL]
    compile=subprocess.run(['javac','-encoding','UTF-8','-d',str(output),*sources],capture_output=True,text=True)
    if compile.returncode:raise RuntimeError(compile.stderr)
    result=subprocess.run(['java','-ea','-cp',str(output),'ru.gravityforest.terrainmorph.PalettePrefilterMockTest'],capture_output=True,text=True)
    if result.returncode:raise RuntimeError(result.stdout+result.stderr)
    print(result.stdout.strip())
