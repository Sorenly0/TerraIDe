package ru.gravityforest.terrainmorph;
import java.util.*;
import net.minecraft.block.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import ru.gravityforest.terrainmorph.core.*;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.Stroke;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.GradientCell;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.GradientSession;
import static ru.gravityforest.terrainmorph.WorldEditWriter.*;
import static ru.gravityforest.terrainmorph.FallingBlockSupport.*;
import static ru.gravityforest.terrainmorph.MaterialCandidateSelector.*;
import static ru.gravityforest.terrainmorph.SurfaceSampler.*;
import static ru.gravityforest.terrainmorph.TerrainMorphMod.insideBrush;
import static ru.gravityforest.terrainmorph.GradientPaletteCommands.validGradientBlock;

/** Ordered solid-material brush and its verified section batching path. */
final class SingleBrushEngine {
    private SingleBrushEngine() {}
    static void applySingleBrushLayerFast(ServerWorld world,BlockPos anchor,Direction face,
            int normal,BrushLayerStencil.Layer layer,TerrainBrushSettings settings,Stroke stroke,
            SectionVoxelVisitSet visited,ru.gravityforest.terrainmorph.core.SingleBrushLayerPlan layerPlan,
            BlockPos.Mutable cursor,BlockPos.Mutable neighborCursor,
            LayerNeighborVisibilityCache neighborVisibility,
            ru.gravityforest.terrainmorph.core.ChunkSectionBatch<BlockState> sectionBatch,
            BlockPos.Mutable batchWriteCursor,LoadedWorldChunkCache directChunks,
            SourceEligibilityMemo eligibility,
            ru.gravityforest.terrainmorph.core.IdentityDecisionMemo<Block> targetMemo) {
        if(layer.halo()<0 || stroke.capped)return;
        Direction.Axis axis=face.getAxis();
        int faceStep=face.getOffsetX()+face.getOffsetY()+face.getOffsetZ();
        int ax=anchor.getX(),ay=anchor.getY(),az=anchor.getZ();
        int minY=world.getBottomY(),maxY=world.getTopYInclusive();
        int eligibleMinY = settings.heightMaskEnabled ? Math.max(minY,settings.natureMinY) : minY;
        int eligibleMaxY = settings.heightMaskEnabled ? Math.min(maxY,settings.natureMaxY) : maxY;
        int centerY = ay + (axis == Direction.Axis.Y ? normal * faceStep : 0);
        int verticalSpan = axis == Direction.Axis.Y ? 0 : layer.halo();
        if (centerY + verticalSpan < eligibleMinY || centerY - verticalSpan > eligibleMaxY)
            return;
        int faceAxis = axis == Direction.Axis.X ? 0 : axis == Direction.Axis.Y ? 1 : 2;
        int planned = layerPlan.prepare(layer,visited,ax,ay,az,normal,faceAxis,faceStep,
                eligibleMinY,eligibleMaxY,1_600_000);
        boolean sparse = planned >= 0;
        int[] uv = sparse ? layerPlan.offsets() : layer.packedUv();
        int count = sparse ? planned : uv.length;
        if(count==0)return;
        // Empty layers may reuse normal neighbors until the first write.
        neighborVisibility.beginLayer(faceAxis, settings.radius >= 6);
        // Read all states in this layer through the same loaded-chunk cache.
        // The scheduler releases the chunk references at the end of its pass.
        BlockState target=settings.paintBlock.getDefaultState();
        String targetId=BlockIdCache.id(settings.paintBlock);
        // A full non-falling cube always preserves the support of any block
        // above it. The target chunk is already verified loaded, so no
        // secondary support reads are necessary for this common material path.
        boolean stableSolidTarget = !(settings.paintBlock instanceof FallingBlock)
                && !target.hasBlockEntity() && target.getFluidState().isEmpty()
                && target.isFullCube(world,anchor);
        boolean batchCandidate = stableSolidTarget && !stroke.affectOtherBlocks
                && settings.depth == 1
                && !settings.foundationTools.contains(settings.studioTool);
        for(int uvIndex=0;uvIndex<count;uvIndex++) {
            int packedUv=uv[uvIndex];
            int u=BrushLayerStencil.u(packedUv),v=BrushLayerStencil.v(packedUv);
            int x=ax,y=ay,z=az;
            switch(axis) {
                case X -> {x+=normal*faceStep;y+=v;z+=u;}
                case Y -> {x+=u;y+=normal*faceStep;z+=v;}
                case Z -> {x+=u;y+=v;z+=normal*faceStep;}
            }
            // Most voxels overlap a previous stamp: reject those before
            // expensive chunk checks and world reads. The visited-set is only
            // populated after validating loaded chunks and height limits.
            if(y<minY || y>maxY)continue;
            if(!sparse && visited.contains(x,y,z))continue;
            long packed=BlockPos.asLong(x,y,z);
            if(!ru.gravityforest.terrainmorph.core.HeightRangeMask.allows(
                    settings.heightMaskEnabled,settings.natureMinY,settings.natureMaxY,y))continue;
            cursor.set(x,y,z);
            BlockState before=neighborVisibility.readCenter(world,cursor,directChunks);
            if(before==null)continue;
            // Keep a bounded cache. On the rare very long stroke, clearing it
            // costs only extra reads, never missed painting or unbounded RAM.
            if(visited.size()>=1_600_000)visited.clear();
            if(!visited.add(x,y,z))continue;
            // Strength is a deterministic function of position. Test it before
            // costly eligibility, block shapes and neighbour scans; visited
            // semantics remain identical even for rejected positions.
            if(!ru.gravityforest.terrainmorph.core.BrushStrengthGate.allows(x,y,z,settings.strength))continue;
            if(before.isAir() || before.equals(target) || !eligibility.allows(before,settings)) continue;
            // The original editable() predicate checked the height restriction
            // above and evaluated isFullCube once. Retain the result for the
            // later batch-safety check, instead of evaluating voxel shape twice.
            boolean beforeFullCube=before.isFullCube(world,cursor);
            if(!ru.gravityforest.terrainmorph.core.SurfaceSamplePolicy.brushSurface(
                    beforeFullCube,!beforeFullCube && before.isIn(BlockTags.LEAVES)))continue;
            // Block material restrictions are fixed for a frozen paint job.
            // Cache both accepted and rejected source materials.
            Boolean targetAllowedFromCache=targetMemo.get(target,before.getBlock());
            if(targetAllowedFromCache==null) {
                targetAllowedFromCache=targetAllowed(settings,BlockIdCache.id(before.getBlock()),targetId);
                targetMemo.put(before.getBlock(),targetAllowedFromCache);
            }
            if(!targetAllowedFromCache)continue;
            // Match the original exposed-surface restriction, independently of
            // which face the player clicked. Interior blocks never become paint
            // targets merely by being inside the 3D brush.
            boolean exposed=SurfaceExposure.isExposed(world,x,y,z,minY,maxY,neighborCursor,face,directChunks,neighborVisibility);
            if(!exposed)continue;
            // Reordering full-cube material changes within a layer is safe
            // when no neighbor physics, foundations or inward writes are used.
            // Non-cube blocks and other complex states retain strict order.
            boolean stableHere = stableSolidTarget && target.isFullCube(world,cursor);
            boolean safe = batchCandidate && stableHere && beforeFullCube
                    && !before.hasBlockEntity() && before.getFluidState().isEmpty()
                    && !(before.getBlock() instanceof FallingBlock);
            if (safe) {
                sectionBatch.add(x,y,z,packed,before);
            } else {
                boolean pendingBatch = !sectionBatch.isEmpty();
                drainSingleSectionBatch(world,sectionBatch,stroke,target,batchWriteCursor,directChunks);
                // A drained batch changes world states. Do not reuse any cached
                // lateral-exposure decisions across the resulting writes.
                if(pendingBatch) neighborVisibility.reset();
                // The read cursor already carries this position; neither
                // Minecraft's synchronous write nor Undo retains the object.
                BlockPos pos=cursor;
                // The state read above is still current unless a preceding
                // batch was just flushed. Other mods cannot edit concurrently
                // on the server thread between these two statements.
                boolean committed=commitReplacement(world,pos,before,target,settings,stroke,
                        stableHere && !pendingBatch,!pendingBatch);
                if(committed) applyInward(world,face,pos,before,target,settings,stroke);
                // Even a failed placement can briefly write then roll back a
                // support block. Discard visibility observations after EVERY
                // non-batched write attempt, not only successful ones.
                neighborVisibility.reset();
            }
            if(stroke.capped)break;
        }
        if (!sectionBatch.isEmpty()) {
            neighborVisibility.reset();
            drainSingleSectionBatch(world,sectionBatch,stroke,target,batchWriteCursor,directChunks);
        }
    }

    /**
     * Apply a section-local batch using loaded chunks for source-state reads.
     * This avoids a world-level chunk lookup for each candidate. Changes are
     * still validated against current chunk state immediately before writing;
     * direct chunk writes remain optional and all other writes use Minecraft's
     * normal world writer. Undo records only successful replacements.
     */
    private static void drainSingleSectionBatch(ServerWorld world,
            ru.gravityforest.terrainmorph.core.ChunkSectionBatch<BlockState> batch,
            Stroke stroke,BlockState target,BlockPos.Mutable cursor,
            LoadedWorldChunkCache directChunks) {
        if(batch.isEmpty())return;
        stroke.batchedCandidates += batch.size();
        stroke.batchedSections += batch.sections();
        // Every queued candidate is a full, non-falling, fluid-free cube with
        // no block entity. Such a target does not require a support/foundation
        // scan. Keep the authoritative loaded-chunk state check at flush time:
        // earlier writes in this batch may have changed the source.
        // Keep the cache alive across flushes of this one layer. The caller
        // releases the WorldChunk references in its enclosing finally block.
        batch.drain((packed,before)->{
            if(stroke.capped)return;
            cursor.set(BlockPos.unpackLongX(packed),BlockPos.unpackLongY(packed),BlockPos.unpackLongZ(packed));
            BlockState current = directChunks.read(world,cursor);
            if (current == null || !current.equals(before)) {
                stroke.batchedConflicts++;
                return;
            }
            if (commitPreparedSolidReplacement(world,cursor,before,target,stroke,directChunks))
                stroke.batchedWrites++;
        });
    }

    static int applySingleBrush(ServerWorld world,TerrainSnapshot snap,TerrainBrushSettings s,boolean preview,
                                         Stroke stroke,Map<BlockPos,BlockState> proposed) {
        int changed=0;
        BlockState target=s.paintBlock.getDefaultState();
        String targetId=BlockIdCache.id(s.paintBlock);
        int width = snap.grid().width();
        int[] offsets = snap.paintOffsets();
        int end = offsets == null ? snap.grid().height() * width : snap.paintCount();
        for(int i = 0; i < end; i++) {
            int offset = offsets == null ? i : offsets[i];
            int row = offset / width, col = offset % width;
            if (!insideBrush(s,col-snap.center(),row-snap.center())) continue;
            BlockPos pos=snap.positions()[row][col];
            BlockState before=snap.states()[row][col];
            if(pos==null || before==null || before.equals(target) || !editable(world,pos,before,s))continue;
            String originalId=BlockIdCache.id(before.getBlock());
            if(!targetAllowed(s,originalId,targetId) || !stableReplacement(world,pos,target,s))continue;
            if(!ru.gravityforest.terrainmorph.core.BrushStrengthGate.allows(
                    pos.getX(),pos.getY(),pos.getZ(),s.strength))continue;
            if(preview) {if(proposed!=null){proposed.put(pos,target);previewFoundation(world,pos,target,s,proposed);}changed++;continue;}
            if(!commitReplacement(world,pos,before,target,s,stroke,true)){
                if(stroke!=null && stroke.capped)return changed;
                continue;
            }
            applyInward(world,snap.face(),pos,before,target,s,stroke);
            changed++;
        }
        return changed;
    }
}
