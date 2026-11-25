import ru.gravityforest.terrainmorph.core.HistoryBatchCursor;

public final class HistoryBatchCursorTest {
    public static void main(String[] args) {
        for (int size : new int[] {0,1,2,4096,4097,100_000}) {
            HistoryBatchCursor cursor = new HistoryBatchCursor(size);
            int processed = 0;
            while (cursor.hasNext()) {
                for (int slice = 0; slice < 512 && cursor.hasNext(); slice++) {
                    int actual = cursor.take();
                    if (actual != size - 1 - processed) throw new AssertionError("order");
                    processed++;
                }
                if (cursor.processed() != processed || cursor.remaining() != size - processed)
                    throw new AssertionError("split count");
                if (cursor.remainingEndExclusive() != size-processed) throw new AssertionError("remaining prefix");
                if (cursor.percent() != (size == 0 ? 100 : (int) ((long) processed*100/size)))
                    throw new AssertionError("progress");
            }
            if (cursor.processed() != size || cursor.percent() != 100) throw new AssertionError("complete");
            try { cursor.take(); throw new AssertionError("exhaustion not enforced"); }
            catch (IllegalStateException expected) { }
        }
        try { new HistoryBatchCursor(-1); throw new AssertionError("negative count"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("HistoryBatchCursorTest OK");
    }
}
