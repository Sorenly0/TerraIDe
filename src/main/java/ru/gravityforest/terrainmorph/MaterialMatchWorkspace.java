package ru.gravityforest.terrainmorph;

import net.minecraft.block.Block;
import ru.gravityforest.terrainmorph.core.ColorScience;
import java.util.List;
import java.util.IdentityHashMap;
import java.util.Set;

/** Frozen, stroke-local material policy and color search caches. */
final class MaterialMatchWorkspace {
    // Lazily allocate only for scheduled color jobs. One-off preview and
    // nature snapshots should not pay for a 2048-entry conversion cache.
    private ru.gravityforest.terrainmorph.core.RgbLabMemo targetLabs;
    ru.gravityforest.terrainmorph.core.RgbLabMemo targetLabs() {
        if (targetLabs == null) targetLabs = new ru.gravityforest.terrainmorph.core.RgbLabMemo();
        return targetLabs;
    }
    // Palette identity is stable for a frozen stroke. Material-median and
    // nature tools sometimes request an exact target block instead of a
    // color match; avoid linear scanning the entire palette per pixel.
    private final java.util.IdentityHashMap<List<MaterialCandidate>,
            java.util.IdentityHashMap<Block,MaterialCandidate>> exactTargets =
            new java.util.IdentityHashMap<>();
    MaterialCandidate exactTarget(List<MaterialCandidate> palette, Block target) {
        java.util.IdentityHashMap<Block,MaterialCandidate> lookup = exactTargets.get(palette);
        if (lookup == null) {
            lookup = new java.util.IdentityHashMap<>();
            for (MaterialCandidate candidate : palette)
                lookup.putIfAbsent(candidate.block(),candidate);
            exactTargets.put(palette,lookup);
        }
        return lookup.get(target);
    }
    // Reuse the same Lab values that nearestEligible() already needs.
    // Both distances keep the original subtraction/sqrt order and threshold.
    boolean improves(int originalRgb, int targetRgb, MaterialCandidate candidate) {
        ru.gravityforest.terrainmorph.core.RgbLabMemo labs = targetLabs();
        ru.gravityforest.terrainmorph.core.ColorScience.Lab target = labs.get(targetRgb);
        return ColorScience.distance(candidate.lab(),target)
                < ColorScience.distance(labs.get(originalRgb),target) - 0.008;
    }
    // One source-policy whitelist per (face-specific candidate list, source block).
    // The list identity keeps different faces and different candidate sets apart.
    private final java.util.IdentityHashMap<List<MaterialCandidate>,
            java.util.IdentityHashMap<Block,List<MaterialCandidate>>> eligibleByPalette =
            new java.util.IdentityHashMap<>();

    List<MaterialCandidate> eligible(List<MaterialCandidate> palette, Block original,
                                     TerrainBrushSettings settings) {
        java.util.IdentityHashMap<Block,List<MaterialCandidate>> bySource = eligibleByPalette.get(palette);
        if (bySource == null) {
            bySource = new java.util.IdentityHashMap<>();
            eligibleByPalette.put(palette,bySource);
        }
        List<MaterialCandidate> filtered = bySource.get(original);
        if (filtered == null) {
            if (bySource.size() > 512) bySource.clear();
            filtered = MaterialCandidateSelector.eligibleCandidates(original,settings,palette);
            bySource.put(original,filtered);
        }
        return filtered;
    }

    // Local smoothing uses a different transition policy, and its temporary
    // candidate list has a different order for every pixel. Cache eligibility
    // against the full face palette, not against that borrowed list.
    private final IdentityHashMap<List<MaterialCandidate>,IdentityHashMap<Block,Set<MaterialCandidate>>> localAllowed=new IdentityHashMap<>();
    MaterialCandidate nearestLocal(int target,Block original,List<MaterialCandidate> local,
                                   List<MaterialCandidate> palette,TerrainBrushSettings settings) {
        var bySource=localAllowed.computeIfAbsent(palette,key->new IdentityHashMap<>());
        var allowed=bySource.get(original);
        if(allowed==null) {
            if(bySource.size()>=512)bySource.clear();
            allowed=java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            allowed.addAll(MaterialCandidateSelector.eligibleCandidates(original,settings,palette,true));
            bySource.put(original,allowed);
        }
        return MaterialCandidateSelector.nearestAllowed(target,original,local,allowed,targetLabs());
    }
}
