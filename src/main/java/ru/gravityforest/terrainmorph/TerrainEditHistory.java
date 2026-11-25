package ru.gravityforest.terrainmorph;

import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.BlockState;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import ru.gravityforest.terrainmorph.core.BoundedHistory;
import ru.gravityforest.terrainmorph.core.CompactChangeLog;
import ru.gravityforest.terrainmorph.core.HistoryBatchCursor;
import ru.gravityforest.terrainmorph.core.NeighborUpdatePolicy;
import static ru.gravityforest.terrainmorph.TerrainMorphMod.*;

/** Undo/redo journal. Large history operations are processed in small server-tick slices. */
final class TerrainEditHistory {
    /** Mutable only while the stroke is active; commit snapshots it into arrays. */
    static final class Change {
        private final long packedPosition;
        private final BlockState before;
        private BlockState after;
        Change(BlockPos pos, BlockState before, BlockState after) {
            this(pos.asLong(), before, after);
        }
        Change(long packedPosition, BlockState before, BlockState after) {
            this.packedPosition = packedPosition;
            this.before = before;
            this.after = after;
        }
        long packedPosition() { return packedPosition; }
        BlockPos pos() { return BlockPos.fromLong(packedPosition); }
        BlockState before() { return before; }
        BlockState after() { return after; }
        void setAfter(BlockState next) { after = next; }
    }
    private record Undo(RegistryKey<World> worldKey, CompactChangeLog<BlockState> changes,
                        boolean affectOtherBlocks) { }
    private static final int MAX_UNDO_ACTIONS = 100;
    private static final int MAX_UNDO_BLOCKS = 300_000;
    private static final int ASYNC_THRESHOLD = 4096;
    private static final int HISTORY_SLICE_BLOCKS = 512;
    private static final int HISTORY_MAX_BLOCKS_PER_TICK = 4096;
    private static final long HISTORY_TIME_PER_TICK_NS = 8_000_000L;
    private static final Map<UUID, BoundedHistory<Undo>> HISTORY = new HashMap<>();
    private static final Map<UUID, HistoryTask> ACTIVE = new java.util.LinkedHashMap<>();

    private TerrainEditHistory() { }

    private static final class HistoryTask implements AutoCloseable {
        final UUID playerId;
        final Undo entry;
        final BoundedHistory<Undo> log;
        final boolean undo;
        final HistoryBatchCursor cursor;
        final CompactChangeLog.Builder<BlockState> applied;
        final int flags;
        final LoadedWorldChunkCache chunks = new LoadedWorldChunkCache();
        final PaintChunkWindow window;
        boolean waiting;
        // Reuse the world-edit cursor across the slice: the journal already
        // stores packed coordinates and never retains a BlockPos object.
        final BlockPos.Mutable editPos = new BlockPos.Mutable();
        int skipped;
        int displayedQuarter;

        HistoryTask(UUID playerId, Undo entry, BoundedHistory<Undo> log, boolean undo,ServerWorld world) {
            this.window=new PaintChunkWindow(world);
            this.playerId = playerId;
            this.entry = entry;
            this.log = log;
            this.undo = undo;
            this.cursor = new HistoryBatchCursor(entry.changes().size());
            // Grow only when writes succeed: conflicted/absent blocks must not
            // cause a second giant temporary allocation during undo/redo.
            this.applied = new CompactChangeLog.Builder<>(Math.min(entry.changes().size(), 4096));
            this.flags = NeighborUpdatePolicy.flags(entry.affectOtherBlocks());
        }
        void beginPass(){waiting=false;window.beginPass();}
        @Override public void close(){window.close();chunks.clear();}
    }

    static boolean isBusy(UUID id) { return ACTIVE.containsKey(id); }

    static void clearPlayer(UUID id) {
        HistoryTask task = ACTIVE.remove(id);
        if (task != null) task.close();
        HISTORY.remove(id);
    }

    static void closeAll(){for(HistoryTask task:ACTIVE.values())task.close();ACTIVE.clear();HISTORY.clear();}

    /** Snapshot only net changes, without creating two intermediary lists of
     * Change/BlockPos records on the server thread. The live journal can then
     * be released by the paint job without affecting undo/redo. */
    static int commit(UUID player, RegistryKey<World> world, Collection<Change> changes,
                      boolean affectOtherBlocks) {
        int count = 0;
        for (Change change : changes) {
            if (!change.before().equals(change.after())) count++;
        }
        if (count == 0) return 0;
        CompactChangeLog.Builder<BlockState> builder = new CompactChangeLog.Builder<>(count);
        for (Change change : changes) {
            if (!change.before().equals(change.after())) {
                builder.add(change.packedPosition(), change.before(), change.after());
            }
        }
        HISTORY.computeIfAbsent(player, id -> new BoundedHistory<>(MAX_UNDO_ACTIONS, MAX_UNDO_BLOCKS))
                .add(new Undo(world, builder.build(), affectOtherBlocks), count);
        return count;
    }

    /** Fast path for paint strokes: the active journal already created a net,
     * immutable packed history without allocating a Change for each block. */
    static int commit(UUID player, RegistryKey<World> world, CompactChangeLog<BlockState> changes,
                      boolean affectOtherBlocks) {
        if (changes.isEmpty()) return 0;
        HISTORY.computeIfAbsent(player, id -> new BoundedHistory<>(MAX_UNDO_ACTIONS, MAX_UNDO_BLOCKS))
                .add(new Undo(world, changes, affectOtherBlocks), changes.size());
        return changes.size();
    }

    static int history(ServerCommandSource source) {
        if (!check(source)) return 0;
        UUID id = source.getPlayer().getUuid();
        BoundedHistory<Undo> log = HISTORY.get(id);
        int undoCount = log == null ? 0 : log.size();
        int redoCount = log == null ? 0 : log.redoSize();
        HistoryTask running = ACTIVE.get(id);
        info(source, "§8[TerraIDE:history] §aИстория: §f" + undoCount + " для Ctrl+Z; " + redoCount
                + " для Ctrl+Y; максимум " + MAX_UNDO_ACTIONS
                + " действий суммарно. Биомы в историю не входят."
                + (running == null ? "" : " §eОбработка " + (running.undo ? "Ctrl+Z" : "Ctrl+Y")
                + ": " + running.cursor.percent() + "%"));
        return undoCount;
    }

    static int clearHistory(ServerCommandSource source) {
        if (!check(source)) return 0;
        UUID id = source.getPlayer().getUuid();
        if (isBusy(id)) { error(source, "Дождись завершения текущей отмены/повтора."); return 0; }
        BoundedHistory<Undo> log = HISTORY.remove(id);
        if (log != null) log.clear();
        info(source, "§8[TerraIDE:clear_history] §aИстория очищена. Мир не изменён.");
        return 1;
    }

    static int invalidateRedo(ServerCommandSource source) {
        if (!check(source)) return 0;
        UUID id = source.getPlayer().getUuid();
        if (isBusy(id)) return 0;
        BoundedHistory<Undo> log = HISTORY.get(id);
        if (log != null) log.invalidateRedo();
        return 1;
    }

    static int undo(ServerCommandSource source) { return beginHistory(source, true); }
    static int redo(ServerCommandSource source) { return beginHistory(source, false); }

    private static int beginHistory(ServerCommandSource source, boolean undo) {
        if (!check(source)) return 0;
        UUID id = source.getPlayer().getUuid();
        if (isBusy(id)) { error(source, "Отмена/повтор уже выполняется."); return 0; }
        BoundedHistory<Undo> log = HISTORY.get(id);
        Undo entry = log == null ? null : undo ? log.peek() : log.peekRedo();
        if (entry == null) { error(source, undo ? "Нет действий для отмены." : "Нет действий для повтора (Ctrl+Y)."); return 0; }
        if (!source.getWorld().getRegistryKey().equals(entry.worldKey())) {
            error(source, undo ? "Последнее действие было в другом измерении. Вернись туда для отмены."
                    : "Повторяемое действие относится к другому измерению.");
            return 0;
        }
        if (undo) log.pop(); else log.popRedo();
        TerrainMorphMod.resetGradientSession(source);
        HistoryTask task = new HistoryTask(id, entry, log, undo,source.getWorld());
        ACTIVE.put(id, task);
        if (entry.changes().size() <= ASYNC_THRESHOLD) {
            // Immediate small edits are bounded by time, not just block count.
            // If a chunk is absent, keep the cursor and resume on a later tick.
            task.beginPass();
            try {
                processSlice(source.getWorld(),task,ASYNC_THRESHOLD,System.nanoTime()+2_000_000L);
                if(!task.cursor.hasNext()){
                    finishTask(source,task,false);ACTIVE.remove(id);task.close();
                    return task.applied.size();
                }
            } catch(RuntimeException ex) {
                ACTIVE.remove(id);task.close();finishTask(source,task,true);throw ex;
            } finally {task.chunks.clear();}
        }
        info(source,"§8[TerraIDE:history] §7"+(undo?"Отмена":"Повтор")+": обработка по координатам.");
        return 1;
    }

    /** Runs after painting. Temporary coordinate leases keep pending history
     * available; live WorldChunk references never survive a tick. */
    static void serverTick(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        long start = System.nanoTime();
        long allowance = Math.min(HISTORY_TIME_PER_TICK_NS, TerrainMorphMod.remainingTickNanos(start));
        // A loaded server must not starve history indefinitely. Reserve at
        // most 1 ms beyond the normal budget; no forced synchronous loading.
        allowance=Math.max(1_000_000L,allowance);
        long deadline = start + allowance;
        int editedThisTick = 0;
        for(HistoryTask task:ACTIVE.values())task.beginPass();
        // One loaded-chunk cache per history task PER TICK rather than per
        // 512-block slice. This preserves fair scheduling between users while
        // avoiding redundant chunk-manager probes for successive slices.
        // Every exit path (including exceptions) releases chunk references.
        try {
            for (int pass = 0; pass < HISTORY_MAX_BLOCKS_PER_TICK / HISTORY_SLICE_BLOCKS
                    && editedThisTick < HISTORY_MAX_BLOCKS_PER_TICK
                    && System.nanoTime() < deadline; pass++) {
                Iterator<Map.Entry<UUID, HistoryTask>> it = ACTIVE.entrySet().iterator();
                if (!it.hasNext()) break;
                while (it.hasNext() && editedThisTick < HISTORY_MAX_BLOCKS_PER_TICK
                        && System.nanoTime() < deadline) {
                    HistoryTask task = it.next().getValue();
                    if(task.waiting)continue;
                    ServerPlayerEntity player = server.getPlayerManager().getPlayer(task.playerId);
                    if (player == null) {
                        task.close();
                        it.remove();
                        continue;
                    }
                    if (!player.getEntityWorld().getRegistryKey().equals(task.entry.worldKey())) {
                        // Do not silently lose an incomplete undo on dimension change.
                        task.close();
                        it.remove();
                        finishTask(player.getCommandSource(), task, true);
                        continue;
                    }
                    int before = task.cursor.processed();
                    try {
                        processSlice(player.getEntityWorld(), task, HISTORY_SLICE_BLOCKS, deadline);
                    } catch (RuntimeException ex) {
                        task.close();
                        it.remove();
                        finishTask(player.getCommandSource(), task, true);
                        error(player.getCommandSource(), "Не удалось продолжить историю: " + ex.getMessage());
                        continue;
                    }
                    editedThisTick += task.cursor.processed() - before;
                    int quarter=task.cursor.percent()/25;
                    if (quarter > task.displayedQuarter && quarter < 4) {
                        task.displayedQuarter=quarter;
                        info(player.getCommandSource(),"§8[TerraIDE:history] §7"
                                + (task.undo ? "Отмена" : "Повтор") + ": " + (quarter*25) + "%.");
                    }
                    if (!task.cursor.hasNext()) {
                        task.close();
                        it.remove();
                        finishTask(player.getCommandSource(), task, false);
                    }
                }
            }
        } finally {
            if(ACTIVE.size()>1) {
                var first=ACTIVE.entrySet().iterator().next();
                UUID id=first.getKey();HistoryTask next=first.getValue();ACTIVE.remove(id);ACTIVE.put(id,next);
            }
            // Cached WorldChunk references are never retained past a server tick.
            // Tasks removed above were cleared before removal; these are active.
            for (HistoryTask task : ACTIVE.values()) task.chunks.clear();
        }
    }

    private static void processSlice(ServerWorld world, HistoryTask task, int maxBlocks, long deadline) {
        LoadedWorldChunkCache chunks = task.chunks;
        int processed = 0;
        CompactChangeLog<BlockState> journal = task.entry.changes();
        BlockPos.Mutable pos = task.editPos;
        boolean undo = task.undo;
        while (task.cursor.hasNext() && processed < maxBlocks) {
            if ((processed & 31) == 0 && System.nanoTime() >= deadline) break;
            int index = task.cursor.peek();
            BlockState before = journal.beforeAt(index);
            BlockState after = journal.afterAt(index);
            BlockState expected = undo ? after : before;
            BlockState target = undo ? before : after;
            long packed = journal.coordinateAt(index);
            pos.set(BlockPos.unpackLongX(packed), BlockPos.unpackLongY(packed),
                    BlockPos.unpackLongZ(packed));
            task.window.prepareHistory(pos);
            if(!task.window.ready()) {task.waiting=true;break;}
            BlockState actual = chunks.read(world, pos);
            if(actual==null)throw new IllegalStateException("Чанк истории недоступен после загрузки.");
            task.cursor.take();
            if (!actual.equals(expected)) task.skipped++;
            else if (world.setBlockState(pos, target, task.flags))
                task.applied.add(packed, before, after);
            else task.skipped++;
            processed++;
        }
    }

    private static void finishTask(ServerCommandSource source, HistoryTask task, boolean interrupted) {
        if (!task.applied.isEmpty()) {
            Undo completed = new Undo(task.entry.worldKey(), task.applied.build(),
                    task.entry.affectOtherBlocks());
            if (task.undo) task.log.pushRedo(completed, task.applied.size());
            else task.log.pushUndo(completed, task.applied.size());
        }
        if (interrupted && task.cursor.hasNext()) {
            // Preserve the untouched prefix as a separate action. All entries
            // have the same original ordering, so subsequent undo/redo is safe.
            CompactChangeLog<BlockState> remaining = task.entry.changes()
                    .prefix(task.cursor.remainingEndExclusive());
            if (!remaining.isEmpty()) {
                Undo unfinished = new Undo(task.entry.worldKey(), remaining, task.entry.affectOtherBlocks());
                if (task.undo) task.log.pushUndo(unfinished, remaining.size());
                else task.log.pushRedo(unfinished, remaining.size());
            }
        }
        String action = task.undo ? "undo" : "redo";
        info(source, "§8[TerraIDE:" + action + "] §a" + (task.undo ? "Отмена" : "Повтор")
                + (interrupted ? " прервана" : " завершён") + ": " + task.applied.size()
                + " блоков, " + task.skipped + " пропущено; Ctrl+Z: " + task.log.size()
                + ", Ctrl+Y: " + task.log.redoSize() + ".");
    }
}
