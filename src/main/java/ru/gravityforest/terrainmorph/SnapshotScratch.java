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
    final MaterialMatchWorkspace materialMatch = new MaterialMatchWorkspace();
    final java.util.IdentityHashMap<Block,String> blockFamilies = new java.util.IdentityHashMap<>();
    // Natural-material lists depend only on a frozen role/source/environment tuple.
    final ru.gravityforest.terrainmorph.core.NaturePaletteMemo naturePalettes =
            new ru.gravityforest.terrainmorph.core.NaturePaletteMemo();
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
