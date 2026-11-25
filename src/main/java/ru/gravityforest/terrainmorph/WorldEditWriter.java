package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.Stroke;
import ru.gravityforest.terrainmorph.core.MaterialFamily;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.NaturePlacementRules;
import ru.gravityforest.terrainmorph.core.NeighborUpdatePolicy;
import ru.gravityforest.terrainmorph.core.SourceBlockMask;
import static ru.gravityforest.terrainmorph.FallingBlockSupport.*;
import static ru.gravityforest.terrainmorph.MaterialCandidateSelector.targetAllowed;
import static ru.gravityforest.terrainmorph.SurfaceSampler.editable;

/** Server-thread-only mutation, foundation rollback, history and depth writes. */
final class WorldEditWriter {
    private WorldEditWriter() {}
    static final int MAX_CHANGED_PER_STROKE=1_000_000;
    /** Sample normal world writes without timing every individual block. The
     * Minecraft call remains fully authoritative; no neighbor, light or sync
     * work is skipped. */
    private static boolean writeVanilla(ServerWorld world,BlockPos pos,BlockState after,
                                        int updateFlags,Stroke stroke) {
        if(stroke==null)return world.setBlockState(pos,after,updateFlags);
        boolean sample=stroke.vanillaWrites.shouldSampleWrite();
        long started=sample?System.nanoTime():0L;
        try {
            return world.setBlockState(pos,after,updateFlags);
        } finally {
            if(sample)stroke.vanillaWrites.recordSample(System.nanoTime()-started);
        }
    }

    /** Write an already validated stable full-cube replacement once.
     *  Called ONLY by the section batch after verifying the expected state.
     *  A fresh immutable coordinate is retained in Undo because cursor is reused. */
    static boolean commitPreparedSolidReplacement(ServerWorld world,BlockPos.Mutable cursor,
            BlockState before,BlockState after,Stroke stroke,
            LoadedWorldChunkCache directChunks) {
        if (stroke.changes.size()>=MAX_CHANGED_PER_STROKE && !stroke.changes.containsKey(cursor)) {
            stroke.capped=true;
            return false;
        }
        boolean applied=writeExpected(world,cursor,before,after,stroke,directChunks,
                NeighborUpdatePolicy.flags(false),stroke.fastChunkWrites
                        && stroke.directPairs.allows(before,after,stroke.directCompatibility));
        if(!applied)return false;
        stroke.changes.record(cursor, before, after);
        return true;
    }

    static boolean commitReplacement(ServerWorld world,BlockPos pos,BlockState before,BlockState after,
                                             TerrainBrushSettings s,Stroke stroke){
        return commitReplacement(world,pos,before,after,s,stroke,false);
    }

    /** Only pass true when the exact replacement state was validated immediately
     *  before this call, with no world writes between validation and commit. */
    static boolean commitReplacement(ServerWorld world,BlockPos pos,BlockState before,BlockState after,
                                             TerrainBrushSettings s,Stroke stroke,boolean placementAlreadyChecked){
        return commitReplacement(world,pos,before,after,s,stroke,placementAlreadyChecked,false);
    }

    /** A state can be reused only if no world-changing operation occurred since
     *  it was read. Never use this shortcut for queued writes or snapshots. */
    static boolean commitReplacement(ServerWorld world,BlockPos pos,BlockState before,BlockState after,
                                             TerrainBrushSettings s,Stroke stroke,
                                             boolean placementAlreadyChecked,boolean stateAlreadyChecked){
        if(stroke==null || before.equals(after)
                || (!stateAlreadyChecked && !world.getBlockState(pos).equals(before))
                || (!placementAlreadyChecked && !stableReplacement(world,pos,after,s)))return false;
        BlockPos foundation=stableMaterialAt(world,pos,after)?null:foundationPosition(world,pos,after,s);
        // Most strokes are far below the limit. Avoid an extra journal hash
        // probe for every replacement; only check exact membership when a
        // new position (and its optional foundation) might cross the cap.
        int size=stroke.changes.size();
        if(size >= MAX_CHANGED_PER_STROKE - (foundation == null ? 0 : 1)) {
            int extra=(stroke.changes.containsKey(pos)?0:1)
                    +(foundation!=null && !stroke.changes.containsKey(foundation)?1:0);
            if(size+extra>MAX_CHANGED_PER_STROKE){stroke.capped=true;return false;}
        }
        int updateFlags = NeighborUpdatePolicy.flags(stroke.affectOtherBlocks);
        BlockState originalFoundation=null;
        if(foundation!=null){
            originalFoundation=world.getBlockState(foundation);
            if(!originalFoundation.isAir() || !writeVanilla(world,foundation,foundationMaterial(after,s),updateFlags,stroke))return false;
        }
        boolean applied=writeExpected(world,pos,before,after,stroke,stroke.otherToolChunks,updateFlags,
                stroke.fastChunkWrites && foundation==null
                        && stroke.directPairs.allows(before,after,stroke.directCompatibility)
                        && before.isFullCube(world,pos) && after.isFullCube(world,pos));
        if(!applied){
            if(foundation!=null)writeVanilla(world,foundation,originalFoundation,updateFlags,stroke);
            return false;
        }
        if(foundation!=null){
            stroke.changes.record(foundation, originalFoundation, foundationMaterial(after,s));
        }
        stroke.changes.record(pos, before, after);
        return true;
    }

    

    static void applyInward(ServerWorld world, Direction face, BlockPos surface,
                                    BlockState original, BlockState target, TerrainBrushSettings settings, Stroke stroke) {
        if (settings.depth <= 1) return;
        applyInward(world,face,surface,original,target,settings,stroke,stroke.inwardCursor);
    }

    private static void applyInward(ServerWorld world, Direction face, BlockPos surface,
                                    BlockState original, BlockState target, TerrainBrushSettings settings,
                                    Stroke stroke, BlockPos.Mutable inwardCursor) {
        if (settings.depth <= 1) return;
        String sourceId = BlockIdCache.id(original.getBlock());
        String targetId = BlockIdCache.id(target.getBlock());
        
        if (NatureBrush.isNatureTool(settings.studioTool)
                && !NaturePlacementRules.allowsInward(targetId)) return;
        final int sx=surface.getX(),sy=surface.getY(),sz=surface.getZ();
        final int dx=-face.getOffsetX(),dy=-face.getOffsetY(),dz=-face.getOffsetZ();
        for (int n = 1; n < settings.depth; n++) {
            // Depth 16 used to allocate 15 immutable BlockPos objects per
            // successful surface voxel. Reuse one cursor without changing order.
            BlockPos pos = inwardCursor.set(sx+n*dx,sy+n*dy,sz+n*dz);
            if (!ru.gravityforest.terrainmorph.core.HeightRangeMask.allows(
                    settings.heightMaskEnabled, settings.natureMinY, settings.natureMaxY, pos.getY())) continue;
            if (pos.getY()<world.getBottomY() || pos.getY()>world.getTopYInclusive()
                    || !world.isChunkLoaded(pos.getX()>>4,pos.getZ()>>4)
                    || stroke.changes.containsKey(pos)) continue;
            if (stroke.changes.size() >= MAX_CHANGED_PER_STROKE) {stroke.capped=true;return;}
            BlockState current = world.getBlockState(pos);
            String currentId = BlockIdCache.id(current.getBlock());
            if (!MaterialFamily.compatible(sourceId,currentId)
                    || !SourceBlockMask.allows(settings.sourceMask,settings.sourceBlocks,currentId)
                    || !targetAllowed(settings,currentId,targetId)
                    || !editable(world,pos,current,settings)) continue;
            BlockState replacement = target;
            if(current.contains(Properties.AXIS) && replacement.contains(Properties.AXIS))
                replacement=replacement.with(Properties.AXIS,current.get(Properties.AXIS));
            if(current.equals(replacement) || !stableReplacement(world,pos,replacement,settings))continue;
            if(!commitReplacement(world,pos,current,replacement,settings,stroke,true) && stroke.capped)return;
        }
    }

    



    /** Both the ordered writer and verified solid batch share one fallback.
     * If a direct write partially succeeds, never overwrite a third state. */
    private static boolean writeExpected(ServerWorld world,BlockPos pos,BlockState before,BlockState after,
            Stroke stroke,LoadedWorldChunkCache chunks,int flags,boolean direct) {
        if(direct) {
            if(DirectChunkWriter.writeVerifiedCompatiblePair(world,pos,before,after,chunks)) {
                stroke.directChunkWrites++;
                return true;
            }
            stroke.directChunkFallbacks++;
            BlockState actual=world.getBlockState(pos);
            if(actual.equals(after))return true;
            if(!actual.equals(before))return false;
        } else if(before.equals(after))return true;
        return writeVanilla(world,pos,after,flags,stroke);
    }

}
