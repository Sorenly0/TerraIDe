package ru.gravityforest.terrainmorph;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import ru.gravityforest.terrainmorph.core.*;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.Stroke;

/** Exclusive working storage of the ordinary brush. Never allocated by filters. */
final class SingleBrushWorkspace {
    private final SectionVoxelVisitSet visited=new SectionVoxelVisitSet();
    private final SingleBrushLayerPlan plan=new SingleBrushLayerPlan();
    private final ChunkSectionBatch<BlockState> batch=new ChunkSectionBatch<>();
    private final BlockPos.Mutable cursor=new BlockPos.Mutable();
    private final BlockPos.Mutable neighbor=new BlockPos.Mutable();
    private final BlockPos.Mutable batchCursor=new BlockPos.Mutable();
    private final LayerNeighborVisibilityCache visibility=new LayerNeighborVisibilityCache();
    private final SourceEligibilityMemo eligibility=new SourceEligibilityMemo();
    private final IdentityDecisionMemo<Block> targetMemo=new IdentityDecisionMemo<>();
    final LoadedWorldChunkCache chunks=new LoadedWorldChunkCache();
    void clearVisibility() { visibility.reset(); }
    void apply(ServerWorld world,BlockPos anchor,Direction face,int normal,BrushLayerStencil.Layer layer,
               TerrainBrushSettings settings,Stroke stroke){
        SingleBrushEngine.applySingleBrushLayerFast(world,anchor,face,normal,layer,settings,stroke,
                visited,plan,cursor,neighbor,visibility,batch,batchCursor,chunks,eligibility,targetMemo);
    }
}
