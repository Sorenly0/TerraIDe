package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import ru.gravityforest.terrainmorph.core.ChunkReadCache;
import ru.gravityforest.terrainmorph.core.LoadedChunkNeighbor;

/** Low-allocation, chunk-safe visibility probe for voxel painting. */
final class SurfaceExposure {
    private static final Direction[] DIRECTIONS = Direction.values();

    private SurfaceExposure() { }

    static boolean isExposed(ServerWorld world, int x, int y, int z, int minY, int maxY,
                             BlockPos.Mutable adjacentPosition) {
        return isExposed(world, x, y, z, minY, maxY, adjacentPosition, null, null, null, null, null);
    }

    /**
     * The user's painted face is checked first, because most visible targets
     * have an open neighbor there. If it is closed, all other faces are still
     * inspected, preserving the old surface predicate exactly.
     */
    static boolean isExposed(ServerWorld world, int x, int y, int z, int minY, int maxY,
                             BlockPos.Mutable adjacentPosition, Direction preferred,
                             ChunkReadCache chunks, ChunkReadCache.Probe loader) {
        return isExposed(world,x,y,z,minY,maxY,adjacentPosition,preferred,chunks,loader,null,null);
    }

    /** Server-side bulk brush path. Resolve already loaded chunks once per
     *  layer rather than repeatedly looking them up for each neighbor. */
    static boolean isExposed(ServerWorld world, int x, int y, int z, int minY, int maxY,
                             BlockPos.Mutable adjacentPosition, Direction preferred,
                             LoadedWorldChunkCache worldChunks) {
        return isExposed(world,x,y,z,minY,maxY,adjacentPosition,preferred,null,null,worldChunks,null);
    }

    /** Reuses center/neighbor reads only within this immutable capture layer. */
    static boolean isExposed(ServerWorld world, int x, int y, int z, int minY, int maxY,
                             BlockPos.Mutable adjacentPosition, Direction preferred,
                             LoadedWorldChunkCache worldChunks, LayerNeighborVisibilityCache layerNeighbors) {
        if (layerNeighbors != null && layerNeighbors.volume() && preferred != null && worldChunks != null)
            return layerNeighbors.exposed(world,x,y,z,minY,maxY,adjacentPosition,preferred,worldChunks);
        return isExposed(world,x,y,z,minY,maxY,adjacentPosition,preferred,null,null,worldChunks,layerNeighbors);
    }

    private static boolean isExposed(ServerWorld world, int x, int y, int z, int minY, int maxY,
                                     BlockPos.Mutable adjacentPosition, Direction preferred,
                                     ChunkReadCache chunks, ChunkReadCache.Probe loader,
                                     LoadedWorldChunkCache worldChunks, LayerNeighborVisibilityCache layerNeighbors) {
        Direction.Axis preferredAxis = preferred == null ? null : preferred.getAxis();
        if (preferred != null && openAt(world, x, y, z, minY, maxY,
                adjacentPosition, preferred, preferredAxis, chunks, loader, worldChunks, layerNeighbors)) return true;
        for (Direction direction : DIRECTIONS) {
            if (direction == preferred) continue;
            if (openAt(world, x, y, z, minY, maxY, adjacentPosition,
                    direction, preferredAxis, chunks, loader, worldChunks, layerNeighbors)) return true;
        }
        return false;
    }

    private static boolean openAt(ServerWorld world, int x, int y, int z, int minY, int maxY,
                                  BlockPos.Mutable adjacentPosition, Direction direction, Direction.Axis preferredAxis,
                                  ChunkReadCache chunks, ChunkReadCache.Probe loader,
                                  LoadedWorldChunkCache worldChunks, LayerNeighborVisibilityCache layerNeighbors) {
        int nx = x + direction.getOffsetX();
        int ny = y + direction.getOffsetY();
        int nz = z + direction.getOffsetZ();
        if (ny < minY || ny > maxY) return false;
        if (worldChunks == null && LoadedChunkNeighbor.needsChunkCheck(x, z, nx, nz)) {
            boolean loaded = chunks == null
                    ? world.isChunkLoaded(nx >> 4, nz >> 4)
                    : chunks.isLoaded(nx, nz, loader);
            if (!loaded) return false;
        }
        adjacentPosition.set(nx, ny, nz);
        // Isolated scans only reuse lateral neighbors.
        if (layerNeighbors != null && worldChunks != null && preferredAxis != null
                && direction.getAxis() != preferredAxis)
            return layerNeighbors.open(world, adjacentPosition, worldChunks);
        BlockState neighbor = worldChunks == null
                ? world.getBlockState(adjacentPosition) : worldChunks.read(world, adjacentPosition);
        return neighbor != null && (neighbor.isAir() || SurfaceSampler.openBrushNeighbor(world, adjacentPosition, neighbor));
    }
}
