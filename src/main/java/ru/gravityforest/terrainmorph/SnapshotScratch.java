package ru.gravityforest.terrainmorph;

import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.LocalSmoothingPalette;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.TerrainSamplingGroups;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;
import java.util.List;

/** Reused for all layers of a single frozen color/tonal stroke. */
final class SnapshotScratch {
    final ru.gravityforest.terrainmorph.core.StringGridWorkspace materials =
            new ru.gravityforest.terrainmorph.core.StringGridWorkspace();
    // Tonal smoothing needs BOTH its material-ID grid and the neighborhood
    // family grid at the same time. Never alias the two backing matrices.
    final ru.gravityforest.terrainmorph.core.StringGridWorkspace tonalFamilies =
            new ru.gravityforest.terrainmorph.core.StringGridWorkspace();
    final LocalSmoothingPalette.CandidateWorkspace<MaterialCandidate> smoothing =
            new LocalSmoothingPalette.CandidateWorkspace<>();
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
    final java.util.IdentityHashMap<Block,String> blockFamilies = new java.util.IdentityHashMap<>();
    // Natural-material lists depend only on a frozen role/source/environment tuple.
    final ru.gravityforest.terrainmorph.core.NaturePaletteMemo naturePalettes =
            new ru.gravityforest.terrainmorph.core.NaturePaletteMemo();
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
    // A partially overlapping RGB/tonal layer still samples all neighbors,
    // but its expensive filter only needs to compute NEW paint destinations.
    // Reuse this mask across the whole server-side stroke.
    private boolean[][] sparseTargets;
    private int targetHeight, targetWidth;
    // Stroke-only color output: only cells marked in sparseTargets are
    // ever consumed. Reuse without filling or copying the entire matrix.
    private int[][] sparseFilterOutput;
    final RgbFilter.SelectedWorkspace rgbSparseWorkspace = new RgbFilter.SelectedWorkspace();
    final TonalNeighborhood.SelectedWorkspace tonalSparseWorkspace =
            new TonalNeighborhood.SelectedWorkspace();

    int[][] sparseOutput(TerrainSnapshot snap) {
        int h = snap.grid().height(), w = snap.grid().width();
        if (sparseFilterOutput == null || sparseFilterOutput.length != h
                || sparseFilterOutput[0].length != w)
            sparseFilterOutput = new int[h][w];
        return sparseFilterOutput;
    }

    boolean[][] sparseTargets(TerrainSnapshot snap) {
        int h = snap.grid().height(), w = snap.grid().width();
        if (h != targetHeight || w != targetWidth) {
            sparseTargets = new boolean[h][w];
            targetHeight = h;
            targetWidth = w;
        }
        int valid = 0, selected = 0;
        BlockPos[][] positions = snap.positions();
        int[][] samples = snap.samplingGrid().rgb();
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if (samples[y][x] >= 0) valid++;
            boolean required = positions[y][x] != null && samples[y][x] >= 0;
            sparseTargets[y][x] = required;
            if (required) selected++;
        }
        // Two-pass morphological filters need a wider dependency halo.
        // At high coverage their normal dense implementation is cheaper.
        return selected > 0 && selected * 4 <= valid ? sparseTargets : null;
    }

    String[][] grid(TerrainSnapshot snapshot) {
        return snapshot.sampleOffsets() == null
                ? materials.prepare(snapshot.grid().height(),snapshot.grid().width())
                : materials.prepareTouched(snapshot.grid().height(),snapshot.grid().width(),
                        snapshot.sampleOffsets(),snapshot.sampledCount());
    }
    String[][] familyGrid(TerrainSnapshot snapshot) {
        return snapshot.sampleOffsets() == null
                ? tonalFamilies.prepare(snapshot.grid().height(),snapshot.grid().width())
                : tonalFamilies.prepareTouched(snapshot.grid().height(),snapshot.grid().width(),
                        snapshot.sampleOffsets(),snapshot.sampledCount());
    }
    String family(Block block) {
        return blockFamilies.computeIfAbsent(block,
                key -> TerrainSamplingGroups.of(BlockIdCache.id(key)));
    }
}
