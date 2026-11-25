package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import ru.gravityforest.terrainmorph.core.RgbFilter;

/**
 * Immutable view of a captured layer. A PaintJob consumes the view before the
 * next capture; when present, paintOffsets is a borrowed, row-major list of
 * actual paint destinations. Samples outside that list are retained for the
 * color filters, but must never be written.
 */
record TerrainSnapshot(RgbFilter.Grid grid, BlockPos[][] positions, BlockState[][] states,
                       int center, Direction face, RgbFilter.Grid samplingGrid,
                       int[] paintOffsets, int paintCount, int sampledCount, int[] sampleOffsets) {
    TerrainSnapshot(RgbFilter.Grid grid, BlockPos[][] positions, BlockState[][] states,
                    int center, Direction face) {
        this(grid,positions,states,center,face,grid,null,0,-1,null);
    }
    TerrainSnapshot(RgbFilter.Grid grid, BlockPos[][] positions, BlockState[][] states,
                    int center, Direction face, RgbFilter.Grid samplingGrid) {
        this(grid,positions,states,center,face,samplingGrid,null,0,-1,null);
    }
    TerrainSnapshot(RgbFilter.Grid grid, BlockPos[][] positions, BlockState[][] states,
                    int center, Direction face, RgbFilter.Grid samplingGrid,
                    int[] paintOffsets, int paintCount, int sampledCount) {
        this(grid,positions,states,center,face,samplingGrid,paintOffsets,paintCount,sampledCount,null);
    }
}
