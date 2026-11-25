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
import static ru.gravityforest.terrainmorph.TerrainMorphMod.materialLookup;
import static ru.gravityforest.terrainmorph.SingleBrushEngine.applySingleBrush;
import static ru.gravityforest.terrainmorph.GradientBrushEngine.applyGradientSnapshot;

/** Evaluates a captured layer and commits replacements in deterministic order. */
final class SnapshotBrushEngine {
    private SnapshotBrushEngine() {}
    /** Traverse sampled positions rather than a full mostly-empty square for sparse layers. */
    private static void populateMaterialIds(TerrainSnapshot snap, String[][] ids) {
        int width=snap.grid().width();
        int[] offsets=snap.sampleOffsets();
        int count=offsets==null ? snap.grid().height()*width : snap.sampledCount();
        for(int i=0;i<count;i++) {
            int offset=offsets==null ? i : offsets[i];
            int row=offset/width,col=offset%width;
            BlockState state=snap.states()[row][col];
            if(state!=null && snap.grid().rgb()[row][col]>=0)
                ids[row][col]=BlockIdCache.id(state.getBlock());
        }
    }

    static int applySnapshot(ServerWorld world, TerrainSnapshot snap, TerrainBrushSettings s,
                                     List<MaterialCandidate> available, boolean preview, Stroke stroke,
                                     Map<BlockPos,BlockState> proposed) {
        return applySnapshot(world,snap,s,available,preview,stroke,proposed,null);
    }

    static int applySnapshot(ServerWorld world, TerrainSnapshot snap, TerrainBrushSettings s,
                                     List<MaterialCandidate> available, boolean preview, Stroke stroke,
                                     Map<BlockPos,BlockState> proposed,TerrainProbe sharedProbe) {
        return applySnapshot(world,snap,s,available,preview,stroke,proposed,sharedProbe,null,null,null,null,null);
    }

    static int applySnapshot(ServerWorld world, TerrainSnapshot snap, TerrainBrushSettings s,
                                     List<MaterialCandidate> available, boolean preview, Stroke stroke,
                                     Map<BlockPos,BlockState> proposed,TerrainProbe sharedProbe,
                                     ColorMatchMemo<Block,MaterialCandidate> sharedSelectionMemo,
                                     Map<String,MaterialCandidate> sharedCandidateLookup,
                                     Map<String,MaterialCandidateSelector.StepPalette> sharedStepPalettes,
                                     GradientMaterialCache sharedGradientMaterials,
                                     SnapshotScratch sharedScratch) {
        return applySnapshot(world,snap,s,available,preview,stroke,proposed,sharedProbe,
                sharedSelectionMemo,sharedCandidateLookup,sharedStepPalettes,sharedGradientMaterials,sharedScratch,null);
    }

    static int applySnapshot(ServerWorld world, TerrainSnapshot snap, TerrainBrushSettings s,
                                     List<MaterialCandidate> available, boolean preview, Stroke stroke,
                                     Map<BlockPos,BlockState> proposed,TerrainProbe sharedProbe,
                                     ColorMatchMemo<Block,MaterialCandidate> sharedSelectionMemo,
                                     Map<String,MaterialCandidate> sharedCandidateLookup,
                                     Map<String,MaterialCandidateSelector.StepPalette> sharedStepPalettes,
                                     GradientMaterialCache sharedGradientMaterials,
                                     SnapshotScratch sharedScratch,int[][] preparedFilter) {
        if (s.studioTool.equals("single_brush"))
            return applySingleBrush(world,snap,s,preview,stroke,proposed);
        if (s.studioTool.equals("gradient_brush"))
            return applyGradientSnapshot(world, snap, s, preview, stroke, proposed,sharedGradientMaterials);
        SnapshotScratch scratch = sharedScratch != null ? sharedScratch : new SnapshotScratch();
        boolean studio = !s.studioTool.equals("none");
        boolean tonalStepping = s.studioTool.equals("tonal_dark") || s.studioTool.equals("tonal_light");
        boolean chromaStepping = s.studioTool.equals("saturation") || s.studioTool.equals("sat_more") || s.studioTool.equals("sat_less");
        boolean temperatureStepping = s.studioTool.equals("temperature");
        boolean stepping = tonalStepping || chromaStepping || temperatureStepping;
        boolean more = s.studioTool.equals("sat_more") || (s.studioTool.equals("saturation") && s.saturationMode.equals("more"));
        boolean darken=s.studioTool.equals("tonal_dark"),warm=s.temperature.equals("warm");
        boolean nature=NatureBrush.isNatureTool(s.studioTool);
        int centerColor=s.anchor<0?snap.grid().rgb()[snap.center()][snap.center()]:s.anchor;
        
        
        
        
        boolean explicitDestination = s.mode.equals("custom") || PaintMask.CUSTOM.equals(s.targetMask);
        boolean localSmoothing = LocalSmoothingPalette.useLocalOnly(s.studioTool,s.operation,
                explicitDestination);
        Map<String,MaterialCandidate> smoothingCatalog = null;
        String[][] smoothingIds = null;
        LocalSmoothingPalette.CandidateWorkspace<MaterialCandidate> smoothingWorkspace =
                localSmoothing ? scratch.smoothing : null;
        if(localSmoothing) {
            smoothingCatalog=sharedCandidateLookup!=null?sharedCandidateLookup:materialLookup(available);
            smoothingIds = scratch.grid(snap);
            populateMaterialIds(snap,smoothingIds);
        }
        int[][] out = preparedFilter != null ? preparedFilter
                : SnapshotFilter.compute(snap,s,preview,sharedScratch!=null,scratch);
        ColorMatchMemo<Block,MaterialCandidate> memo = sharedSelectionMemo != null
                ? sharedSelectionMemo : new ColorMatchMemo<>();
        Map<String,MaterialCandidateSelector.StepPalette> steppingPalettes=
                sharedStepPalettes!=null?sharedStepPalettes:new HashMap<>();
        
        
        String[][] blendIds = null;
        int[][] blendDepths = snap.grid().heights();
        Map<String,MaterialCandidate> blendCandidates = null;
        if (s.studioTool.equals("blend_scatter")) {
            blendIds = scratch.grid(snap);
            populateMaterialIds(snap,blendIds);
            blendCandidates=sharedCandidateLookup!=null?sharedCandidateLookup:materialLookup(available);
        }
        Map<String, MaterialCandidate> natureCandidates = null;
        NatureBrush.Options natureOptions = null;
        TerrainProbe.Observation[][] terrainObservations = null;
        TerrainProbe probe = sharedProbe;
        if (nature) {
            natureCandidates=sharedCandidateLookup!=null?sharedCandidateLookup:materialLookup(available);
            if (probe == null) probe = new TerrainProbe(world);
            natureOptions = probe.options(s);
            terrainObservations = probe.observationGrid(snap.grid().height(),snap.grid().width(),
                    snap.paintOffsets(),snap.paintCount());
            int natureWidth = snap.grid().width();
            int[] natureOffsets = snap.paintOffsets();
            int natureEnd = natureOffsets == null ? snap.grid().height() * natureWidth : snap.paintCount();
            for(int i=0;i<natureEnd;i++) {
                int offset = natureOffsets == null ? i : natureOffsets[i];
                int row = offset / natureWidth, col = offset % natureWidth;
                if(!insideBrush(s,col-snap.center(),row-snap.center())
                        || snap.states()[row][col]==null || snap.grid().rgb()[row][col]<0) continue;
                BlockPos pos=snap.positions()[row][col];
                if(pos==null || !ColorCatalog.isNatural(snap.states()[row][col].getBlock())
                        || (!preview && stroke!=null && stroke.changes.containsKey(pos))) continue;
                terrainObservations[row][col]=probe.observe(pos,snap.face());
            }
        }
        int count = 0;
        // Modern 3D layers hand us exactly the eligible destinations. Filters
        // still see the full sampled neighborhood; only the final paint loop
        // skips invalid and already-covered grid cells. Legacy snapshots keep
        // the original dense traversal. Offsets are row-major in both paths.
        int paintWidth = snap.grid().width();
        int[] paintOffsets = snap.paintOffsets();
        int paintLimit = paintOffsets != null ? snap.paintCount()
                : snap.grid().height() * paintWidth;
        for (int paintIndex = 0; paintIndex < paintLimit; paintIndex++) {
            int offset = paintOffsets != null ? paintOffsets[paintIndex] : paintIndex;
            int row = offset / paintWidth, col = offset % paintWidth;
            int dX = col - snap.center(), dZ = row - snap.center();
            if (!insideBrush(s,dX,dZ)) continue;
            int originalColor = snap.grid().rgb()[row][col];
            if (originalColor < 0) continue;
            BlockPos pos = snap.positions()[row][col];
            BlockState before = snap.states()[row][col];
            if (pos == null || before == null) continue;
            
            
            if (!preview && stroke != null && stroke.changes.containsKey(pos)) continue;
            Block desiredBlock = null;
            int target = out[row][col];
            if (studio) {
                int anchor = centerColor;
                if (anchor < 0) anchor = originalColor;
                switch (s.studioTool) {
                    case "harmony" -> target = s.strength <= 0 ? originalColor
                            : sharedScratch == null
                            ? ColorScience.harmonize(originalColor,anchor,s.harmony,s.strength)
                            : ColorScience.harmonize(scratch.materialMatch.targetLabs().get(originalColor),
                                    scratch.materialMatch.targetLabs().get(anchor),s.harmony,s.strength);
                    // Temperature is a discrete material step below; its
                    // intermediate RGB target was computed and then ignored.
                    case "temperature" -> { }
                    case "tone" -> target = sharedScratch == null
                            ? ColorScience.balance(originalColor,anchor,s.strength)
                            : ColorScience.balance(scratch.materialMatch.targetLabs().get(originalColor),
                                    scratch.materialMatch.targetLabs().get(anchor),s.strength);
                    case "material_median" -> desiredBlock = materialMedian(snap, row, col, s.kernel, s.maxSlope, s.squareKernel);
                    case "nature_cliff", "nature_forest", "nature_moss", "nature_shore", "nature_talus",
                            "nature_strata", "nature_transition", "nature_weather", "nature_grass" -> {
                        
                        
                        if (!ColorCatalog.isNatural(before.getBlock())
                                || !NatureBrush.allowsHeight(pos.getY(), natureOptions)) continue;
                        TerrainProbe.Observation observation=terrainObservations[row][col];
                        if(observation==null)continue;
                        
                        
                        String environment = probe.environment(pos, s.natureEnvironment);
                        String sourceId = BlockIdCache.id(before.getBlock());
                        NatureBrush.Choice choice = NatureBrush.choose(s.studioTool,
                                observation.surface(),observation.context(),natureOptions,environment,
                                sourceId,observation.nearbyRockId(),s.natureGeology,scratch.naturePalettes);
                        if (!choice.active()) continue;
                        
                        List<String> materials = scratch.naturePalettes.compatible(choice.role(),environment,
                                sourceId,observation.nearbyRockId(),s.natureGeology);
                        for (int materialOffset = 0; materialOffset < materials.size(); materialOffset++) {
                            String candidateId = materials.get((choice.paletteIndex() + materialOffset) % materials.size());
                            
                            
                            if (!GeologyProfile.allowedNatureCandidate(candidateId,sourceId,
                                    environment,s.natureGeology)) continue;
                            
                            
                            if (!TerrainTransitionPolicy.allowsNatureClay(sourceId,candidateId,
                                    observation.surface().waterProximity(),
                                    observation.surface().slopeDegrees())) continue;
                            
                            
                            if (NaturePlacementRules.topOnly(candidateId)
                                    && !NaturePlacementRules.allows(candidateId,
                                            observation.surface().slopeDegrees(),
                                            natureTopExposed(world,pos))) continue;
                            MaterialCandidate candidate = natureCandidates.get(candidateId);
                            if (candidate != null && !stableReplacement(world,pos,candidate.block().getDefaultState(),s)) continue;
                            if (candidate != null && targetAllowed(s, sourceId, candidateId)) {
                                desiredBlock = candidate.block();
                                break;
                            }
                        }
                        if (desiredBlock == null) continue;
                    }
                    case "blend_scatter" -> {
                        String originalId=BlockIdCache.id(before.getBlock());
                        Map<String,MaterialCandidate> catalog=blendCandidates;
                        String targetId=BlendScatter.choose(blendIds,blendDepths,row,col,
                                2*s.kernel+1,s.maxSlope,s.strength,
                                pos.getX(),pos.getY(),pos.getZ(),
                                id -> targetAllowed(s,originalId,id)
                                        && catalog.containsKey(id));
                        if (targetId == null) continue;
                        desiredBlock = catalog.get(targetId).block();
                    }
                    case "tonal_dark", "tonal_light", "saturation", "sat_more", "sat_less" -> {  }
                    case "tonal_median", "tonal_erode", "tonal_dilate", "tonal_open", "tonal_close", "gradient", "rgb_median", "rgb_mean", "rgb_gaussian", "rgb_contrast", "rgb_brighten", "rgb_darken" -> {
                        
                    }
                    default -> { continue; }
                }
            }
            MaterialCandidate chosen;
            if (stepping) {
                chosen = chromaStepping
                        ? chromaStep(before.getBlock(), originalColor, available, more, s, s.saturationSteps,steppingPalettes)
                        : temperatureStepping
                        ? temperatureStep(before.getBlock(),originalColor,available,warm,
                                s,s.strength,s.temperatureKeepLight,steppingPalettes)
                        : tonalStep(before.getBlock(), originalColor, available, darken,s,steppingPalettes);
                
                
                
            } else if (desiredBlock != null) {
                // The indexed lookup preserves the first candidate for a given
                // block, exactly matching the previous palette-order scan.
                MaterialCandidate direct = scratch.materialMatch.exactTarget(available,desiredBlock);
                chosen = direct != null && targetAllowed(s,BlockIdCache.id(before.getBlock()),
                        direct.id()) ? direct : null;
            } else {
                // Reuse the target-color search per source block without string keys.
                Block sourceBlock = before.getBlock();
                boolean cached = !localSmoothing && memo.contains(sourceBlock,target);
                chosen = cached ? memo.get(sourceBlock,target) : null;
                if (!cached) {
                    if(localSmoothing) {
                        List<MaterialCandidate> localCandidates=smoothingWorkspace.candidates(
                                snap.grid(),smoothingIds,row,col,s.kernel,s.maxSlope,s.squareKernel,
                                smoothingCatalog);
                        chosen=scratch.materialMatch.nearestLocal(target,before.getBlock(),localCandidates,available,s);
                    } else chosen = MaterialCandidateSelector.nearestEligible(target,before.getBlock(),
                            scratch.materialMatch.eligible(available,before.getBlock(),s),
                            sharedScratch == null ? null : scratch.materialMatch.targetLabs());
                    
                    
                    
                    if(!localSmoothing)memo.put(sourceBlock,target,chosen);
                }
            }
            if (chosen == null || chosen.block().equals(before.getBlock())) continue;
            
            
            
            if (!nature
                    && !TerrainTransitionPolicy.allowsAutomaticClay(
                            BlockIdCache.id(before.getBlock()),
                            BlockIdCache.id(chosen.block()),
                            explicitDestination)) continue;
            
            
            if (!stepping && desiredBlock == null
                    && !(sharedScratch != null ? scratch.materialMatch.improves(originalColor,target,chosen)
                    : ColorScience.distance(chosen.rgb(),target)
                            < ColorScience.distance(originalColor,target) - 0.008)) continue;
            BlockState after = chosen.block().getDefaultState();
            if (nature
                    && NaturePlacementRules.topOnly(BlockIdCache.id(after.getBlock()))
                    && !NaturePlacementRules.allows(
                            BlockIdCache.id(after.getBlock()),
                            terrainObservations[row][col].surface().slopeDegrees(),
                            natureTopExposed(world,pos))) continue;
            if (!stableReplacement(world,pos,after,s)) continue;
            if (preview && proposed != null){proposed.put(pos,after);previewFoundation(world,pos,after,s,proposed);}
            if (!preview) {
                if(!commitReplacement(world,pos,before,after,s,stroke,true)){
                    if(stroke!=null && stroke.capped)return count;
                    continue;
                }
                
                applyInward(world, snap.face(), pos, before, after, s, stroke);
            }
            count++;
        }
        return count;
    }


    

    private static boolean natureTopExposed(ServerWorld world, BlockPos pos) {
        BlockPos above = pos.up();
        if (above.getY() > world.getTopYInclusive()
                || !world.isChunkLoaded(above.getX() >> 4,above.getZ() >> 4)) return false;
        BlockState state = world.getBlockState(above);
        return !state.isFullCube(world,above) && state.getFluidState().isEmpty();
    }
}
