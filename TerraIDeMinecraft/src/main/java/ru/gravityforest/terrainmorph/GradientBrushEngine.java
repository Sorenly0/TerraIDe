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

/** Gradient overlap policy, stroke progress and material selection. */
final class GradientBrushEngine {
    private GradientBrushEngine() {}
    private static final int MAX_GRADIENT_FIELD=75_000;
    static int applyGradientSnapshot(ServerWorld world, TerrainSnapshot snap, TerrainBrushSettings s,
                                            boolean preview, Stroke stroke,
                                            Map<BlockPos,BlockState> proposed,
                                            GradientMaterialCache sharedMaterials) {
        GradientMaterialCache palettes=sharedMaterials!=null
                ? sharedMaterials : new GradientMaterialCache(world,s);
        List<Block> activeStops=palettes.activeStops();
        if(activeStops.isEmpty())return 0;
        GradientSession session = TerrainEditingSessions.gradient(s.owner);
        if (session == null || !session.worldKey.equals(world.getRegistryKey())
                || !session.palette.equals(activeStops)) {
            if (preview) session = null;
            else {
                session = new GradientSession(world.getRegistryKey(), activeStops);
                TerrainEditingSessions.setGradient(s.owner, session);
            }
        }
        
        
        BlockPos center = snap.positions()[snap.center()][snap.center()];
        // Legacy commands can still estimate travel from snapshot centers. Batched
        // paint jobs set an exact, precomputed position for the entire stroke.
        if(!preview && session!=null && center!=null && !Double.isFinite(s.gradientStrokeProgress)) {
            if(session.lastStampCenter!=null) {
                double distance=Math.sqrt(center.getSquaredDistance(session.lastStampCenter));
                
                
                if(distance<=s.radius*4.0)session.travelled+=distance;
            }
            session.lastStampCenter=center;
        }
        double pathProgress=Double.isFinite(s.gradientStrokeProgress)
                ? Math.clamp(s.gradientStrokeProgress,0.0,1.0)
                : session==null?0.0:
                Math.clamp(session.travelled/Math.max(1.0,s.radius*6.0),0.0,1.0);
        int changed = 0;
        int width = snap.grid().width();
        int[] offsets = snap.paintOffsets();
        int end = offsets == null ? snap.grid().height() * width : snap.paintCount();
        for (int i = 0; i < end; i++) {
            int offset = offsets == null ? i : offsets[i];
            int row = offset / width, col = offset % width;
            int dx = col - snap.center(), dy = row - snap.center();
            if (!insideBrush(s,dx,dy)) continue;
            BlockPos pos = snap.positions()[row][col];
            BlockState before = snap.states()[row][col];
            if (pos == null || before == null || snap.grid().rgb()[row][col] < 0) continue;
            GradientCell old = session == null ? null : session.cells.get(pos);
            BlockState original = old == null ? before : old.original;
            if (old != null && !before.equals(old.current)) continue;
            double relativeX=dx,relativeY=dy;
            double centerDistanceSquared=relativeX*relativeX+relativeY*relativeY;
            // On overlapping stamps prefer the closest brush centre, not a blend
            // of whichever earlier stamp happened to reach this block first.
            if(old!=null && old.distanceSquared<=centerDistanceSquared)continue;
            double radial = BrushFootprint.influence(s.brushShape,dx,dy,s.radius,s.brushHeight);
            // Progress is linear along the full path; the alternate mode goes
            // from the centre to the edge of each stamp.
            double position = s.gradientContinue ? pathProgress : 1.0-radial;
            double curved = 1.0-GradientBezier.apply(1.0-position,s.gradientCurve);
            
            
            GradientMaterialCache.Selection compatible=palettes.forSource(original.getBlock());
            if(compatible.empty())continue;
            Block target=compatible.at(curved,pos.getX(),pos.getY(),pos.getZ());
            if (!validGradientBlock(target, world)) continue;
            BlockState after = target.getDefaultState();
            
            if (original.contains(Properties.AXIS) && after.contains(Properties.AXIS))
                after = after.with(Properties.AXIS, original.get(Properties.AXIS));
            if (!stableReplacement(world,pos,after,s)) continue;
            if (preview) {
                if (!before.equals(after)) {
                    if (proposed != null){proposed.put(pos,after);previewFoundation(world,pos,after,s,proposed);}
                    changed++;
                }
                continue;
            }
            if (stroke == null) return changed;
            if (stroke.changes.size() >= MAX_CHANGED_PER_STROKE && !stroke.changes.containsKey(pos)) {
                stroke.capped = true; return changed;
            }
            if (old == null && session.cells.size() >= MAX_GRADIENT_FIELD) {
                
                
                
                java.util.Iterator<BlockPos> oldest = session.cells.keySet().iterator();
                if (oldest.hasNext()) { oldest.next(); oldest.remove(); }
            }
            if (!before.equals(after) && !commitReplacement(world,pos,before,after,s,stroke,true)) {
                if(stroke.capped)return changed;
                continue;
            }
            GradientCell cell = old;
            if (cell == null) {
                cell = new GradientCell(original, position, centerDistanceSquared);
                session.cells.put(pos, cell);
            }
            cell.influence = position;
            cell.distanceSquared = centerDistanceSquared;
            cell.current = after;
            if (before.equals(after)) continue;
            applyInward(world,snap.face(),pos,before,after,s,stroke);
            changed++;
        }
        return changed;
    }
}
