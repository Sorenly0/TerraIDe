package ru.gravityforest.terrainmorph.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import ru.gravityforest.terrainmorph.ColorCatalog;
import ru.gravityforest.terrainmorph.core.BrushFootprint;
import ru.gravityforest.terrainmorph.core.BrushVolume;
import ru.gravityforest.terrainmorph.core.GradientWeights;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.NatureEnvironment;
import ru.gravityforest.terrainmorph.core.GeologyProfile;
import ru.gravityforest.terrainmorph.core.PalettePatchPreview;
import ru.gravityforest.terrainmorph.core.WorldPreviewPlan;
import ru.gravityforest.terrainmorph.core.WorldPreviewHeightCache;






public final class WorldColorPreview {
    private WorldColorPreview() { }
    public record Cell(BlockPos pos, Direction face, int rgb) { }
    private static final int MAX_HEIGHT_SEARCH = 4;

    public static List<Cell> collect(ClientWorld world, BlockHitResult hit) {
        String tool = TerrainMorphScreen.previewTool();
        boolean nature = NatureBrush.isNatureTool(tool);
        if (!nature && !tool.equals("gradient_brush")) return List.of();
        Direction face = hit.getSide();
        BlockPos anchor = hit.getBlockPos();
        int radius = TerrainMorphScreen.radius();
        int brushHeight=TerrainMorphScreen.brushHeight();
        String shape=TerrainMorphScreen.brushShape();
        int outerRadius=Math.max(radius,brushHeight);
        int budget = tool.equals("nature_shore") ? 64 : WorldPreviewPlan.MAX_VISIBLE_CELLS;
        int stride = WorldPreviewPlan.stride(outerRadius, budget);
        int search = Math.min(MAX_HEIGHT_SEARCH, TerrainMorphScreen.previewRelief());
        NatureBrush.Options options = TerrainMorphScreen.previewNatureOptions();
        List<String> palette = TerrainMorphScreen.previewGradientStops();
        List<Integer> weights = GradientWeights.normalize(palette, TerrainMorphScreen.previewGradientWeights());
        PalettePatchPreview.Prepared groundDistribution = PalettePatchPreview.prepare(
                weights, TerrainMorphScreen.previewPatch(), TerrainMorphScreen.previewSeed(), "ground");
        PalettePatchPreview.Prepared cliffDistribution = PalettePatchPreview.prepare(
                weights, TerrainMorphScreen.previewPatch(), TerrainMorphScreen.previewSeed(), "cliff");
        ArrayList<Cell> result = new ArrayList<>(Math.min(budget, WorldPreviewPlan.MAX_VISIBLE_CELLS));
        int first = WorldPreviewPlan.firstSampleCoordinate(outerRadius, stride);
        Direction.Axis axis = face.getAxis();
        int ax = anchor.getX(), ay = anchor.getY(), az = anchor.getZ();
        BlockPos.Mutable sampled = new BlockPos.Mutable();
        BlockPos.Mutable inFront = new BlockPos.Mutable();
        // Height samples are read only during this preview pass; their world
        // state cannot be held beyond it, when chunks could change.
        HeightSampler heights = nature && axis == Direction.Axis.Y ? new HeightSampler(world) : null;
        // The same replacement ID occurs repeatedly within one palette.
        java.util.HashMap<String,Block> replacementBlocks = new java.util.HashMap<>();
        // Iterate only the old sampling lattice: at large brush radii this
        // avoids scanning hundreds of thousands of points that cannot render.
        for(int v = first; v<=outerRadius; v+=stride)for(int u=first;u<=outerRadius;u+=stride) {
            if (!BrushFootprint.contains(shape,u,v,radius,brushHeight)) continue;
            int bx=ax,by=ay,bz=az;
            switch(axis) {
                case X -> {by+=v;bz+=u;}
                case Y -> {bx+=u;bz+=v;}
                case Z -> {bx+=u;by+=v;}
            }
            if(!findExposed(world,bx,by,bz,face,search,sampled,inFront)
                    || !TerrainMorphScreen.previewHeightAllowed(sampled.getY()))continue;
            BlockPos point = sampled;
            int normal=(point.getX()-anchor.getX())*face.getOffsetX()
                    +(point.getY()-anchor.getY())*face.getOffsetY()
                    +(point.getZ()-anchor.getZ())*face.getOffsetZ();
            if(!BrushVolume.contains(shape,u,v,normal,radius,brushHeight))continue;
            BlockState state=world.getBlockState(point);
            String oldId=Registries.BLOCK.getId(state.getBlock()).toString();
            if(!TerrainMorphScreen.previewSourceAllowed(oldId))continue;
            if(nature && (!ColorCatalog.isNatural(state.getBlock()) || !NatureBrush.allowsHeight(point.getY(),options)))continue;
            String chosen=null;
            if(nature) {
                boolean side = face.getAxis()!=Direction.Axis.Y;
                double slope=90.0, concavity=0.0;
                if (!side) {
                    int px=point.getX(), py=point.getY(), pz=point.getZ();
                    int east=heights.height(px+1,py,pz);
                    int west=heights.height(px-1,py,pz);
                    int south=heights.height(px,py,pz+1);
                    int north=heights.height(px,py,pz-1);
                    slope=Math.toDegrees(Math.atan(Math.hypot((east-west)/2.0,(south-north)/2.0)));
                    concavity=Math.clamp(((east+west+south+north)/4.0-py)/4.0,-1.0,1.0);
                }
                
                double water=tool.equals("nature_shore")?waterDistance(world,point):0.0;
                NatureBrush.Surface surface=new NatureBrush.Surface(slope,concavity,water,
                        point.getX(),point.getY(),point.getZ());
                String worldBiome=world.getBiome(point).getKey()
                        .map(key -> key.getValue().toString()).orElse("minecraft:plains");
                String environment=NatureEnvironment.resolve(TerrainMorphScreen.previewEnvironment(),worldBiome);
                NatureBrush.Choice choice=NatureBrush.choose(tool,surface,NatureBrush.Context.neutral(),
                        options,environment,oldId,oldId,TerrainMorphScreen.previewGeology());
                if(!choice.active())continue;
                
                
                List<String> choices=GeologyProfile.compatible(choice.role(),environment,oldId,oldId,TerrainMorphScreen.previewGeology());
                for(int step=0;step<choices.size();step++) {
                    String id=choices.get((choice.paletteIndex()+step)%choices.size());
                    if(TerrainMorphScreen.previewTargetAllowed(oldId,id)) {chosen=id;break;}
                }
            } else if(!palette.isEmpty()) {
                int index=(face.getAxis()==Direction.Axis.Y?groundDistribution:cliffDistribution)
                        .pick(point.getX(),point.getZ());
                if(index>=0 && index<palette.size() && TerrainMorphScreen.previewTargetAllowed(oldId,palette.get(index)))
                    chosen=palette.get(index);
            }
            if(chosen==null || chosen.equals(oldId))continue;
            Block selected=replacementBlocks.get(chosen);
            if(selected==null) {
                Identifier blockId=Identifier.tryParse(chosen);
                if(blockId==null || !Registries.BLOCK.containsId(blockId))continue;
                selected=Registries.BLOCK.get(blockId);
                replacementBlocks.put(chosen,selected);
            }
            int rgb=colorOf(world,point,chosen,selected);
            result.add(new Cell(point.toImmutable(),face,rgb));
        }
        return List.copyOf(result);
    }

    private static boolean findExposed(ClientWorld world,int bx,int by,int bz,
            Direction face,int search,BlockPos.Mutable pos,BlockPos.Mutable ahead) {
        int dx=face.getOffsetX(),dy=face.getOffsetY(),dz=face.getOffsetZ();
        int minY=world.getBottomY(),maxY=world.getTopYInclusive();
        for(int j=0;j<=search;j++) {
            for(int side=0;side<(j==0?1:2);side++) {
                int d=side==0?j:-j;
                pos.set(bx+dx*d,by+dy*d,bz+dz*d);
                ahead.set(bx+dx*(d+1),by+dy*(d+1),bz+dz*(d+1));
                if(pos.getY()<minY || pos.getY()>maxY
                        || ahead.getY()<minY || ahead.getY()>maxY
                        || !world.isChunkLoaded(pos) || !world.isChunkLoaded(ahead))continue;
                BlockState current=world.getBlockState(pos);
                BlockState front=world.getBlockState(ahead);
                if(current.isAir() || !current.getFluidState().isEmpty()
                        || !current.isFullCube(world,pos) || front.isFullCube(world,ahead)
                        || !front.getFluidState().isEmpty()) continue;
                return true;
            }
        }
        return false;
    }

    /** Reusable cursors plus a short-lived 3D height memo avoid revisiting the
     * same 9-block scan for slope, concavity and neighboring preview cells. */
    private static final class HeightSampler {
        final ClientWorld world;
        final WorldPreviewHeightCache heights = new WorldPreviewHeightCache();
        final BlockPos.Mutable pos = new BlockPos.Mutable();
        final BlockPos.Mutable front = new BlockPos.Mutable();
        final WorldPreviewHeightCache.Probe resolver = this::scan;
        HeightSampler(ClientWorld world) {this.world=world;}
        int height(int x,int y,int z) {return heights.get(x,y,z,resolver);}
        private int scan(int x,int y,int z) {
            int minY=world.getBottomY(),maxY=world.getTopYInclusive();
            for(int delta=MAX_HEIGHT_SEARCH;delta>=-MAX_HEIGHT_SEARCH;delta--) {
                int ny=y+delta;
                if(ny<minY || ny+1>maxY)continue;
                pos.set(x,ny,z);
                front.set(x,ny+1,z);
                if(!world.isChunkLoaded(pos) || !world.isChunkLoaded(front))continue;
                BlockState solid=world.getBlockState(pos);
                BlockState above=world.getBlockState(front);
                if(solid.isFullCube(world,pos) && !above.isFullCube(world,front)) return ny;
            }
            return y;
        }
    }

    private static double waterDistance(ClientWorld world,BlockPos p) {
        double proximity=0;
        BlockPos.Mutable near=new BlockPos.Mutable();
        int px=p.getX(),py=p.getY(),pz=p.getZ();
        int minY=world.getBottomY(),maxY=world.getTopYInclusive();
        for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++) {
            int dist2=dx*dx+dz*dz;
            if(dist2>16)continue;
            for(int dy=-2;dy<=1;dy++) {
                int y=py+dy;
                if(y<minY || y>maxY)continue;
                near.set(px+dx,y,pz+dz);
                if(!world.isChunkLoaded(near))continue;
                if(world.getFluidState(near).isIn(FluidTags.WATER)) {
                    proximity=Math.max(proximity,1.0-Math.sqrt(dist2)/5.0);break;
                }
            }
        }
        return proximity;
    }

    private static int colorOf(ClientWorld world,BlockPos pos,String id,Block block) {
        Integer cached=TexturePaletteAnalyzer.color(id);
        return cached!=null?cached&0xFFFFFF:block.getDefaultState().getMapColor(world,pos).color&0xFFFFFF;
    }
}
