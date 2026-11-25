import java.util.Random;
import ru.gravityforest.terrainmorph.core.CompactChangeLog;
import ru.gravityforest.terrainmorph.core.MutableChangeLog;

/** Regression: terminal seal preserves insertion order, logical size and undo states. */
public final class JournalSealOwnershipTest {
    public static void main(String[] args) {
        Random random = new Random(0x7615ea1L);
        for (int size : new int[] {0,1,63,64,65,4096,4097,100_000,300_000}) {
            MutableChangeLog<String> live = new MutableChangeLog<>();
            for (int i = 0; i < size; i++) live.record(i * 4099L - 900_000, "a" + i, "b" + i);
            CompactChangeLog<String> snapshot = live.snapshotNetChanges();
            CompactChangeLog<String> owned = live.sealNetChanges();
            if (owned.size() != size) throw new AssertionError("wrong logical size " + size);
            try { owned.coordinateAt(size); throw new AssertionError("exposed spare capacity"); }
            catch (IndexOutOfBoundsException expected) { /* normal */ }
            for (int i = 0; i < size; i++) {
                if (owned.coordinateAt(i) != snapshot.coordinateAt(i)
                        || !owned.beforeAt(i).equals(snapshot.beforeAt(i))
                        || !owned.afterAt(i).equals(snapshot.afterAt(i)))
                    throw new AssertionError("mismatch " + i);
            }
            try { live.record(123, "x", "y"); throw new AssertionError("unsealed"); }
            catch (IllegalStateException expected) { /* normal */ }
        }
        for (int round = 0; round < 30; round++) {
            MutableChangeLog<Integer> live = new MutableChangeLog<>();
            int size = 5_000 + round * 239;
            for (int i = 0; i < size; i++) live.record(i, i, i + 1);
            for (int i = 0; i < size; i++) if (random.nextBoolean()) live.record(i, -1, i);
            CompactChangeLog<Integer> expected = live.snapshotNetChanges();
            CompactChangeLog<Integer> actual = live.sealNetChanges();
            if (actual.size() != expected.size()) throw new AssertionError("filtered length");
            for (int i = 0; i < expected.size(); i++) {
                if (actual.coordinateAt(i) != expected.coordinateAt(i)
                        || !actual.beforeAt(i).equals(expected.beforeAt(i))
                        || !actual.afterAt(i).equals(expected.afterAt(i)))
                    throw new AssertionError("filtered journal");
            }
        }
        System.out.println("JournalSealOwnershipTest passed");
    }
}
