package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import ru.gravityforest.terrainmorph.core.CompactChangeLog;
import ru.gravityforest.terrainmorph.core.MutableChangeLog;

/** Active stroke journal: primitive coordinates, dense states and no per-edit objects. */
final class StrokeChanges {
    private final MutableChangeLog<BlockState> entries = new MutableChangeLog<>();
    private CompactChangeLog<BlockState> completedHistory;

    int size() { return entries.size(); }
    boolean containsKey(BlockPos pos) { return entries.contains(pos.asLong()); }
    boolean containsPacked(long packedPosition) { return entries.contains(packedPosition); }
    void record(BlockPos pos, BlockState before, BlockState after) {
        entries.record(pos.asLong(), before, after);
    }
    // Finishing a stroke is idempotent: diagnostic code and older callers may
    // ask for the completed snapshot more than once. The buffers are sealed
    // only on the first call, and each subsequent call sees the same history.
    CompactChangeLog<BlockState> snapshotNetChanges() {
        if (completedHistory == null) completedHistory = entries.sealNetChanges();
        return completedHistory;
    }
}
