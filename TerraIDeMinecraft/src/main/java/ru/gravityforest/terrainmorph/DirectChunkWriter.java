package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;
import ru.gravityforest.terrainmorph.core.NeighborUpdatePolicy;

/**
 * Experimental chunk-level writer for inert, opaque material-to-material changes.
 * Only called on the server thread and only after the brush has validated both
 * states, masks, permissions, and world-border constraints.
 *
 * WorldChunk.setBlockState() updates the chunk's section storage and bookkeeping.
 * Unlike World.setBlockState(), it does not do world-level listener dispatch:
 * queue the position for normal server chunk update packets explicitly.
 *
 * Do not use for lighting changes, fluids, block entities, tickable or unknown
 * states, or when normal neighbor updates are requested. The fallback stays
 * on World.setBlockState() for all such cases.
 */
final class DirectChunkWriter {
    private DirectChunkWriter() { }

    /**
     * Local to a single batch drain. A cached chunk is never retained between
     * game ticks, when the chunk could have been unloaded or replaced.
     */

    static boolean write(ServerWorld world, BlockPos pos, BlockState expected,
                         BlockState target, LoadedWorldChunkCache cache) {
        return writeInternal(world, pos, expected, target, cache, false);
    }

    /**
     * Batch-only entry point. The caller has already compared the live state
     * with expected immediately before invoking this method on the server
     * thread; no intervening world mutation is allowed. Skipping the second
     * source-state lookup is significant for large, contiguous paint strokes.
     */
    static boolean writePreviouslyChecked(ServerWorld world, BlockPos pos, BlockState expected,
                                          BlockState target, LoadedWorldChunkCache cache) {
        return writeInternal(world, pos, expected, target, cache, true);
    }

    /**
     * Used exclusively after the section batch has checked the live state AND
     * the scanner has verified both full cubes at this exact coordinate. Only
     * position-independent light/fluid/entity checks are repeated here.
     */
    static boolean writeVerifiedFullCubes(ServerWorld world, BlockPos pos, BlockState expected,
                                          BlockState target, LoadedWorldChunkCache cache) {
        return writeInternal(world, pos, expected, target, cache, true, true, false);
    }

    /**
     * Used only when DirectWritePairMemo has allowed this exact immutable pair,
     * and the brush has separately validated the two full-cube shapes at pos.
     * All untrusted callers must use write/writePreviouslyChecked instead.
     */
    static boolean writeVerifiedCompatiblePair(ServerWorld world, BlockPos pos, BlockState expected,
                                                BlockState target, LoadedWorldChunkCache cache) {
        return writeInternal(world, pos, expected, target, cache, true, true, true);
    }

    private static boolean writeInternal(ServerWorld world, BlockPos pos, BlockState expected,
                                         BlockState target, LoadedWorldChunkCache cache, boolean stateChecked) {
        return writeInternal(world, pos, expected, target, cache, stateChecked, false, false);
    }

    private static boolean writeInternal(ServerWorld world, BlockPos pos, BlockState expected,
                                         BlockState target, LoadedWorldChunkCache cache,
                                         boolean stateChecked, boolean verifiedFullCubes,
                                         boolean verifiedCompatiblePair) {
        WorldChunk chunk = cache.get(world,pos.getX() >> 4,pos.getZ() >> 4);
        if (chunk == null) return false;
        if (!stateChecked && !chunk.getBlockState(pos).equals(expected)) return false;
        // The memo's compatibility certificate covers only position-independent
        // properties. A non-certified call must still check all of them here.
        if (!verifiedCompatiblePair) {
            if (expected.getLuminance() != target.getLuminance()
                    || expected.getOpacity() != target.getOpacity()) return false;
            if (!expected.getFluidState().isEmpty() || !target.getFluidState().isEmpty()
                    || expected.hasBlockEntity() || target.hasBlockEntity()) return false;
        }
        if (!verifiedFullCubes && (!expected.isFullCube(world,pos) || !target.isFullCube(world,pos))) return false;

        // Timing is sampled sparsely: no per-voxel clock reads on the hot path.
        boolean sample = cache.shouldSampleDirectWrite();
        long setStarted = sample ? System.nanoTime() : 0L;
        // Vanilla WorldChunk.setBlockState returns the old state on success,
        // or null when the placement was not performed.  The caller has already
        // validated the source state in this synchronous server-thread batch.
        // This removes one expensive chunk palette read per successful block.
        BlockState displaced = chunk.setBlockState(pos, target, NeighborUpdatePolicy.flags(false));
        long setFinished = sample ? System.nanoTime() : 0L;
        if (displaced == null) return false;
        if (!displaced.equals(expected)) {
            // Another world mutation or non-vanilla writer changed the source.
            // Do not tell the history a wrong before-state.  The surrounding
            // caller re-reads the live state before any fallback is attempted.
            return false;
        }
        cache.markDirtyOnce(pos.getX() >> 4, pos.getZ() >> 4, chunk);
        // Vanilla coalesces positions into section-delta packets once per tick.
        // Each successful change still requires notification here. We deliberately
        // do not duplicate that queue with a second TerraIDE networking layer.
        long syncStarted = sample ? System.nanoTime() : 0L;
        world.getChunkManager().markForUpdate(pos);
        cache.directWriteSucceeded();
        if (sample) cache.recordDirectWriteSample(setFinished-setStarted,
                System.nanoTime()-syncStarted);
        return true;
    }
}
