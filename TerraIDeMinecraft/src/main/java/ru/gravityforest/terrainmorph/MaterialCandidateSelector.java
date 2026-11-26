package ru.gravityforest.terrainmorph;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.ColorCandidateDistance;
import ru.gravityforest.terrainmorph.core.RgbLabMemo;
import ru.gravityforest.terrainmorph.core.MaterialFamily;
import ru.gravityforest.terrainmorph.core.MaskRules;
import ru.gravityforest.terrainmorph.core.PaintMask;
import ru.gravityforest.terrainmorph.core.TonalSteps;
import ru.gravityforest.terrainmorph.core.ToolMaterialPolicy;
import ru.gravityforest.terrainmorph.core.TerrainTransitionPolicy;

final class MaterialCandidateSelector {
    private MaterialCandidateSelector() { }
    static boolean targetAllowed(TerrainBrushSettings settings, String originalId, String replacementId) {
        return ToolMaterialPolicy.allows(settings.studioTool, settings.targetMask, settings.targetBlocks,
                originalId, replacementId);
    }
    private static final java.util.concurrent.ConcurrentHashMap<Block,Boolean> UNSAFE_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    static boolean isUnsafe(Block block) {
        return UNSAFE_CACHE.computeIfAbsent(block,MaterialCandidateSelector::computeUnsafe);
    }

    private static boolean computeUnsafe(Block block) {
        BlockState state = block.getDefaultState();
        String id = Registries.BLOCK.getId(block).getPath();
        return block == Blocks.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR
                || block == Blocks.BEDROCK || block == Blocks.BARRIER
                || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || id.contains("command_block") || id.contains("structure_block") || id.equals("jigsaw")
                || id.equals("end_portal") || id.equals("end_gateway") || id.equals("light");
    }

    static List<MaterialCandidate> candidates(ColorCatalog catalog, ServerWorld world, TerrainBrushSettings settings) {
        return candidates(catalog,world,settings,Direction.UP);
    }

    static List<MaterialCandidate> candidates(ColorCatalog catalog,ServerWorld world,TerrainBrushSettings settings,Direction face) {
        List<MaterialCandidate> list = new ArrayList<>();
        for (ColorCatalog.Entry entry : catalog.entries()) {
            Block block = entry.block();
            if (isUnsafe(block)) continue;
            if (!block.getDefaultState().isFullCube(world, BlockPos.ORIGIN)) continue;
            if (settings.mode.equals("safe") && !ColorCatalog.isDefaultSafe(block)
                    && !PaintMask.ALL.equals(settings.targetMask)
                    && !PaintMask.CUSTOM.equals(settings.targetMask)) continue;
            if (PaintMask.ALL.equals(settings.targetMask)
                    && Registries.BLOCK.getId(block).getPath().contains("glazed_terracotta")) continue;
            if (settings.mode.equals("natural") && !ColorCatalog.isNatural(block)) continue;
            if (settings.mode.equals("custom") && !settings.custom.contains(block)) continue;
            
            
            if (PaintMask.CUSTOM.equals(settings.targetMask)) {
                if (!settings.targetBlocks.contains(entry.id())) continue;
            } else if (!MaskRules.source(settings.targetMask,entry.id())) continue;
            int rgb=catalog.color(block,face);
            list.add(new MaterialCandidate(block,rgb,ColorScience.toLab(rgb),
                    MaterialFamily.of(entry.id()),entry.id()));
        }
        return list;
    }

    /** Reuse each source block's eligible palette for all voxels in a job. */
    record StepPalette(List<MaterialCandidate> candidates,
                       ru.gravityforest.terrainmorph.core.PreparedColorSteps.Workspace steps) {
        MaterialCandidate choose(ru.gravityforest.terrainmorph.core.PreparedColorSteps.Workspace.Mode mode,
                                 int rgb,boolean direction,int amount,boolean light) {
            int index=steps.choose(mode,rgb,direction,amount,light);
            return index<0?null:candidates.get(index);
        }
    }

    private static StepPalette stepPalette(Block original,List<MaterialCandidate> available,
                                           TerrainBrushSettings settings,
                                           java.util.Map<String,StepPalette> cache) {
        String source=BlockIdCache.id(original);
        StepPalette existing=cache.get(source);
        if(existing!=null)return existing;
        List<MaterialCandidate> matches=new ArrayList<>();
        for(MaterialCandidate entry:available)
            if(targetAllowed(settings,source,entry.id()))matches.add(entry);
        int[] colors=new int[matches.size()];
        for(int index=0;index<colors.length;index++)colors[index]=matches.get(index).rgb();
        StepPalette palette=new StepPalette(List.copyOf(matches),new ru.gravityforest.terrainmorph.core.PreparedColorSteps.Workspace(colors));
        cache.put(source,palette);
        return palette;
    }

    static MaterialCandidate tonalStep(Block original,int rgb,List<MaterialCandidate> available,
                                       boolean darken,TerrainBrushSettings settings) {
        return tonalStep(original,rgb,available,darken,settings,new java.util.HashMap<>());
    }

    static MaterialCandidate tonalStep(Block original,int rgb,List<MaterialCandidate> available,
                                       boolean darken,TerrainBrushSettings settings,
                                       java.util.Map<String,StepPalette> cache) {
        StepPalette palette=stepPalette(original,available,settings,cache);
        return palette.choose(ru.gravityforest.terrainmorph.core.PreparedColorSteps.Workspace.Mode.TONAL,rgb,darken,0,false);
    }

    static MaterialCandidate chromaStep(Block original,int rgb,List<MaterialCandidate> available,
                                        boolean increase,TerrainBrushSettings settings,int steps) {
        return chromaStep(original,rgb,available,increase,settings,steps,new java.util.HashMap<>());
    }

    static MaterialCandidate chromaStep(Block original,int rgb,List<MaterialCandidate> available,
                                        boolean increase,TerrainBrushSettings settings,int steps,
                                        java.util.Map<String,StepPalette> cache) {
        StepPalette palette=stepPalette(original,available,settings,cache);
        return palette.choose(ru.gravityforest.terrainmorph.core.PreparedColorSteps.Workspace.Mode.CHROMA,rgb,increase,steps,false);
    }

    static MaterialCandidate temperatureStep(Block original,int rgb,List<MaterialCandidate> available,
                                              boolean warm,TerrainBrushSettings settings,int strength,boolean keepLight) {
        return temperatureStep(original,rgb,available,warm,settings,strength,keepLight,new java.util.HashMap<>());
    }

    static MaterialCandidate temperatureStep(Block original,int rgb,List<MaterialCandidate> available,
                                              boolean warm,TerrainBrushSettings settings,int strength,boolean keepLight,
                                              java.util.Map<String,StepPalette> cache) {
        StepPalette palette=stepPalette(original,available,settings,cache);
        return palette.choose(ru.gravityforest.terrainmorph.core.PreparedColorSteps.Workspace.Mode.TEMPERATURE,rgb,warm,strength,keepLight);
    }

    /** A frozen paint job can decide source/target policy once per source block
     * and face palette, instead of once for each target color evaluation. */
    static List<MaterialCandidate> eligibleCandidates(Block original, TerrainBrushSettings settings,
                                                      List<MaterialCandidate> list) {
        return eligibleCandidates(original,settings,list,false);
    }

    static List<MaterialCandidate> eligibleCandidates(Block original,TerrainBrushSettings settings,
                                                      List<MaterialCandidate> list,boolean terrainTransitions) {
        String sourceId=BlockIdCache.id(original);
        boolean naturalFilter=terrainTransitions || switch (settings.studioTool) {
            case "tone", "tonal_median", "tonal_erode", "tonal_dilate", "tonal_open", "tonal_close",
                    "rgb_gaussian", "rgb_mean", "rgb_median" -> true;
            default -> false;
        };
        boolean compatibleFamily=naturalFilter && PaintMask.SAME.equals(settings.targetMask);
        boolean automaticClay=settings.mode.equals("custom") || PaintMask.CUSTOM.equals(settings.targetMask);
        ArrayList<MaterialCandidate> result=new ArrayList<>();
        for(MaterialCandidate candidate:list) {
            String candidateId=candidate.id();
            if ((compatibleFamily
                    ? TerrainTransitionPolicy.automaticCompatible(sourceId,candidateId)
                    : targetAllowed(settings,sourceId,candidateId))
                    && TerrainTransitionPolicy.allowsAutomaticClay(sourceId,candidateId,automaticClay))
                result.add(candidate);
        }
        return result;
    }

    /** Input was already filtered for source block and settings. Keep the same
     * Lab distance, original-block bias, and original iteration order. */
    static MaterialCandidate nearestEligible(int target, Block original,List<MaterialCandidate> eligible) {
        return nearestEligible(target,original,eligible,null);
    }

    /** Preserve source bias and candidate order; only cache the immutable Lab
     * conversion shared by different source-block searches within a stroke. */
    static MaterialCandidate nearestEligible(int target, Block original,
                                             List<MaterialCandidate> eligible, RgbLabMemo labs) {
        return nearestAllowed(target,original,eligible,null,labs);
    }

    static MaterialCandidate nearestAllowed(int target,Block original,List<MaterialCandidate> eligible,
                                             java.util.Set<MaterialCandidate> allowed,RgbLabMemo labs) {
        ColorScience.Lab aim=labs == null ? ColorScience.toLab(target) : labs.get(target);
        MaterialCandidate chosen=null;
        double best=Double.POSITIVE_INFINITY;
        for(MaterialCandidate candidate:eligible) {
            if(allowed!=null && !allowed.contains(candidate))continue;
            ColorScience.Lab lab=candidate.lab();
            double dl=lab.l()-aim.l(),da=lab.a()-aim.a(),db=lab.b()-aim.b();
            double squared=dl*dl+da*da+db*db;
            boolean originalBlock=candidate.block().equals(original);
            if(!ColorCandidateDistance.couldImprove(squared,best,originalBlock))continue;
            double distance=Math.sqrt(squared);
            if(ColorCandidateDistance.better(distance,best,originalBlock)) {
                best=distance;
                chosen=candidate;
            }
        }
        return chosen;
    }

    static MaterialCandidate nearestCandidate(int target, Block original, TerrainBrushSettings settings, List<MaterialCandidate> list) {
        return nearestCandidate(target,original,settings,list,false);
    }

    static MaterialCandidate nearestCandidate(int target, Block original, TerrainBrushSettings settings,
                                              List<MaterialCandidate> list,boolean terrainTransitions) {
        return nearestEligible(target,original,eligibleCandidates(original,settings,list,terrainTransitions));
    }

}
