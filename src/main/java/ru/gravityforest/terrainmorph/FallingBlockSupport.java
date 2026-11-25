package ru.gravityforest.terrainmorph;

import java.util.Map;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FallingBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;



final class FallingBlockSupport {
    private FallingBlockSupport() { }
    



    static BlockPos unsupportedBase(ServerWorld world,BlockPos target) {
        BlockPos cursor=target.down();
        for(int i=0;i<64;i++) {
            if(cursor.getY()<world.getBottomY()
                    || !world.isChunkLoaded(cursor.getX()>>4,cursor.getZ()>>4))return null;
            BlockState state=world.getBlockState(cursor);
            if(state.getBlock() instanceof FallingBlock) {
                cursor=cursor.down();
                continue;
            }
            return cursor;
        }
        return null;
    }

    static boolean stableMaterialAt(ServerWorld world, BlockPos pos, BlockState target) {
        if(!(target.getBlock() instanceof FallingBlock))return true;
        BlockPos base=unsupportedBase(world,pos);
        if(base==null)return false;
        BlockState state=world.getBlockState(base);
        return !(state.getBlock() instanceof FallingBlock)
                && state.isFullCube(world,base) && state.getFluidState().isEmpty();
    }

    


    static boolean preservesSupportAbove(ServerWorld world,BlockPos pos,BlockState replacement) {
        BlockPos above=pos.up();
        if(above.getY()>world.getTopYInclusive())return true;
        if(!world.isChunkLoaded(above.getX()>>4,above.getZ()>>4))return false;
        return !(world.getBlockState(above).getBlock() instanceof FallingBlock)
                || replacement.isFullCube(world,pos) && replacement.getFluidState().isEmpty();
    }

    static BlockPos foundationPosition(ServerWorld world,BlockPos pos,BlockState replacement,TerrainBrushSettings s) {
        if(!(replacement.getBlock() instanceof FallingBlock)
                || !s.foundationTools.contains(s.studioTool))return null;
        BlockPos base=unsupportedBase(world,pos);
        if(base==null)return null;
        BlockState existing=world.getBlockState(base);
        
        
        
        return existing.isAir() && existing.getFluidState().isEmpty()?base:null;
    }
    static BlockState foundationMaterial(BlockState falling,TerrainBrushSettings s) {
        if(falling.isOf(Blocks.SAND))return Blocks.SANDSTONE.getDefaultState();
        
        
        
        
        
        
        if(falling.isOf(Blocks.RED_SAND))return Blocks.STONE.getDefaultState();
        return Blocks.STONE.getDefaultState();
    }
    static boolean stableReplacement(ServerWorld world,BlockPos pos,BlockState replacement,TerrainBrushSettings s) {
        if(!preservesSupportAbove(world,pos,replacement))return false;
        return stableMaterialAt(world,pos,replacement) || foundationPosition(world,pos,replacement,s)!=null;
    }
    static void previewFoundation(ServerWorld world,BlockPos pos,BlockState after,TerrainBrushSettings s,
                                          Map<BlockPos,BlockState> proposed){
        if(proposed==null || stableMaterialAt(world,pos,after))return;
        BlockPos base=foundationPosition(world,pos,after,s);
        if(base!=null)proposed.put(base,foundationMaterial(after,s));
    }
}
