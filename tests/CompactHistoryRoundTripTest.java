import ru.gravityforest.terrainmorph.core.CompactChangeLog;
import ru.gravityforest.terrainmorph.core.HistoryBatchCursor;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** Reverse undo, forward redo, conflicts and interrupted-operation order. */
public final class CompactHistoryRoundTripTest {
    public static void main(String[] args) {
        final int count = 100_000;
        CompactChangeLog.Builder<Integer> original = new CompactChangeLog.Builder<>(count);
        Map<Long, Integer> world = new HashMap<>();
        Random random = new Random(873);
        for (int i = 0; i < count; i++) {
            long pos = (((long)i) << 33) ^ random.nextLong();
            original.add(pos, i, i + 1);
            world.put(pos, i + 1);
        }
        CompactChangeLog<Integer> log = original.build();
        CompactChangeLog.Builder<Integer> applied = new CompactChangeLog.Builder<>(4096);
        HistoryBatchCursor cursor = new HistoryBatchCursor(log.size());
        // Simulate interruption midway through a reverse-ordered undo.
        for (int i = 0; i < 37_000; i++) {
            int index = cursor.take();
            long pos = log.coordinateAt(index);
            if (!world.get(pos).equals(log.afterAt(index))) throw new AssertionError("undo conflict");
            world.put(pos, log.beforeAt(index));
            applied.add(pos, log.beforeAt(index), log.afterAt(index));
        }
        CompactChangeLog<Integer> undone = applied.build();
        CompactChangeLog<Integer> stillUndo = log.prefix(cursor.remainingEndExclusive());
        if (undone.size() != 37_000 || stillUndo.size() != count - 37_000)
            throw new AssertionError("interrupt splits");
        // Ctrl+Y operates in reverse order of the applied journal, restoring
        // the original order of writes (as the old list implementation did).
        HistoryBatchCursor redo = new HistoryBatchCursor(undone.size());
        while (redo.hasNext()) {
            int index = redo.take();
            long pos = undone.coordinateAt(index);
            if (!world.get(pos).equals(undone.beforeAt(index))) throw new AssertionError("redo conflict");
            world.put(pos, undone.afterAt(index));
        }
        for (int i = 0; i < log.size(); i++) {
            if (!world.get(log.coordinateAt(i)).equals(log.afterAt(i)))
                throw new AssertionError("round-trip");
        }
        // Prefix must be a snapshot, unaffected by further traversal and
        // independent of the action that was moved to the redo stack.
        for (int i = 0; i < stillUndo.size(); i++) {
            if (stillUndo.coordinateAt(i) != log.coordinateAt(i))
                throw new AssertionError("prefix order");
        }
        System.out.println("CompactHistoryRoundTripTest OK");
    }
}
