from pathlib import Path
import subprocess, tempfile

src = Path(__file__).resolve().parents[1] / 'src/main/java/ru/gravityforest/terrainmorph'
files = {
'net/minecraft/block/Block.java': '''package net.minecraft.block; public final class Block {public final String id; public Block(String id){this.id=id;}}''',
'net/minecraft/fluid/FluidState.java': '''package net.minecraft.fluid;public record FluidState(boolean empty){public boolean isEmpty(){return empty;}}''',
'net/minecraft/block/BlockState.java': '''package net.minecraft.block;import net.minecraft.fluid.FluidState;public final class BlockState{private final Block block;private final boolean entity,empty;public BlockState(Block block,boolean entity,boolean empty){this.block=block;this.entity=entity;this.empty=empty;}public Block getBlock(){return block;}public boolean hasBlockEntity(){return entity;}public FluidState getFluidState(){return new FluidState(empty);}}''',
'ru/gravityforest/terrainmorph/TerrainBrushSettings.java': '''package ru.gravityforest.terrainmorph; import java.util.*;public final class TerrainBrushSettings{public String sourceMask="all",source="terrain";public Set<String> sourceBlocks=new HashSet<>();}''',
'ru/gravityforest/terrainmorph/BlockIdCache.java': '''package ru.gravityforest.terrainmorph;import net.minecraft.block.Block;public final class BlockIdCache{static String id(Block b){return b.id;}}''',
'ru/gravityforest/terrainmorph/ColorCatalog.java': '''package ru.gravityforest.terrainmorph;import net.minecraft.block.Block;public final class ColorCatalog{static boolean isNatural(Block b){return b.id.endsWith("stone");}}''',
'ru/gravityforest/terrainmorph/MaterialCandidateSelector.java': '''package ru.gravityforest.terrainmorph;import net.minecraft.block.Block;public final class MaterialCandidateSelector{static boolean isUnsafe(Block b){return b.id.equals("minecraft:barrier");}}''',
'ru/gravityforest/terrainmorph/SourceEligibilityMemoMockTest.java': '''package ru.gravityforest.terrainmorph;
import net.minecraft.block.*;import java.util.*;
public final class SourceEligibilityMemoMockTest {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 public static void main(String[]args){
  TerrainBrushSettings settings=new TerrainBrushSettings();SourceEligibilityMemo memo=new SourceEligibilityMemo();
  BlockState stone=new BlockState(new Block("minecraft:stone"),false,true);
  BlockState wool=new BlockState(new Block("minecraft:wool"),false,true);
  BlockState danger=new BlockState(new Block("minecraft:barrier"),false,true);
  BlockState fluid=new BlockState(new Block("minecraft:stone"),false,false);
  BlockState entity=new BlockState(new Block("minecraft:stone"),true,true);
  check(memo.allows(stone,settings),"natural source allowed");
  check(!memo.allows(wool,settings),"unnatural source blocked");
  check(!memo.allows(danger,settings),"unsafe blocked");
  check(!memo.allows(fluid,settings),"fluid blocked");
  check(!memo.allows(entity,settings),"entity blocked");
  check(memo.allows(stone,settings),"cache reuse");
  TerrainBrushSettings another=new TerrainBrushSettings();another.source="all";
  check(memo.allows(wool,another),"different frozen settings clear cache");
  another.sourceMask="custom";another.sourceBlocks.add("minecraft:stone");
  // Repeated processing never reuses mutable settings. Compare fresh snapshot.
  TerrainBrushSettings only=new TerrainBrushSettings();only.source="all";only.sourceMask="custom";only.sourceBlocks.add("minecraft:stone");
  check(memo.allows(stone,only),"only list permits stone");
  check(!memo.allows(wool,only),"only list excludes wool");
  System.out.println("SourceEligibilityMemoMockTest passed");
 }
}'''
}

with tempfile.TemporaryDirectory() as d:
    root=Path(d);sources=[]
    for name, content in files.items():
        path=root/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_text(content);sources.append(str(path))
    sources += [str(src/'SourceEligibilityMemo.java'),str(src/'core/IdentityDecisionMemo.java'),
                str(src/'core/SourceBlockMask.java'),str(src/'core/MaskRules.java'),
                str(src/'core/MaterialFamily.java'),str(src/'core/GradientCategories.java'),str(src/'core/PaintMask.java')]
    out=root/'out';out.mkdir()
    r=subprocess.run(['javac','-encoding','UTF-8','-d',str(out)]+sources,capture_output=True,text=True)
    if r.returncode: raise RuntimeError('compile failed: '+r.stderr)
    r=subprocess.run(['java','-ea','-cp',str(out),'ru.gravityforest.terrainmorph.SourceEligibilityMemoMockTest'],capture_output=True,text=True)
    if r.returncode: raise RuntimeError('runtime failed: '+r.stderr)
    print(r.stdout.strip())
