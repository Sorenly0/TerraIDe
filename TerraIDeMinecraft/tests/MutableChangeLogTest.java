import java.util.*;
import ru.gravityforest.terrainmorph.core.MutableChangeLog;
import ru.gravityforest.terrainmorph.core.CompactChangeLog;

/** Active journal must match LinkedHashMap semantics without allocating entries. */
public final class MutableChangeLogTest {
    public static void main(String[] args) {
        MutableChangeLog<String> actual = new MutableChangeLog<>();
        LinkedHashMap<Long,String[]> expected = new LinkedHashMap<>();
        Random random = new Random(4132041L);
        int steps = 140_000;
        for (int i=0; i<steps; i++) {
            // Mix duplicates, negative/zero/positive, and colliding positions.
            long packed = i % 7 == 0 ? -(long)(i % 419) * 0x1000000L
                    : (long)(random.nextInt(45_000) - 22_500);
            String before = "before:" + (i % 19);
            String after = i % 11 == 0 ? before : "after:" + (i % 23);
            actual.record(packed, before, after);
            String[] old = expected.get(packed);
            if (old != null) old[1] = after;
            else expected.put(packed, new String[]{before,after});
            if (i % 271 == 0) {
                assert actual.contains(packed);
                assert actual.original(packed).equals(expected.get(packed)[0]);
                assert actual.replacement(packed).equals(expected.get(packed)[1]);
            }
        }
        assert actual.size() == expected.size();
        CompactChangeLog<String> snapshot=actual.snapshotNetChanges();
        int expectedNet=0;
        for (Map.Entry<Long,String[]> entry:expected.entrySet()) {
            String[] values=entry.getValue();
            if(values[0].equals(values[1]))continue;
            assert snapshot.coordinateAt(expectedNet)==entry.getKey();
            assert snapshot.beforeAt(expectedNet).equals(values[0]);
            assert snapshot.afterAt(expectedNet).equals(values[1]);
            expectedNet++;
        }
        assert snapshot.size()==expectedNet;
        // A restored original is omitted, even after several rewrites.
        MutableChangeLog<String> canceled=new MutableChangeLog<>();
        canceled.record(0L,"stone","granite");
        canceled.record(0L,"dirt","stone");
        canceled.record(Long.MIN_VALUE,"air","air");
        assert canceled.size()==2;
        assert canceled.snapshotNetChanges().size()==0;
        assert !canceled.contains(999999999L);
        assert canceled.original(0L).equals("stone");
        // Stable snapshot: additional writes do not mutate already committed history.
        CompactChangeLog<String> sealed=actual.snapshotNetChanges();
        actual.record(123456789L,"stone","dirt");
        assert sealed.size()==expectedNet;
        System.out.println("MutableChangeLogTest OK; operations="+steps+", distinct="+expected.size());
    }
}
