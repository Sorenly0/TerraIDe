import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.ChunkSectionBatch;

/** Verify the primitive section index preserves original grouped insertion order. */
public final class ChunkSectionBatchIndexTest {
    public static void main(String[] args) {
        ChunkSectionBatch<Integer> batch = new ChunkSectionBatch<>();
        Random random = new Random(0x5B17A12L);
        for (int round = 0; round < 80; round++) {
            Map<Long,List<Integer>> reference = new LinkedHashMap<>();
            int count = round % 7 == 0 ? 6000 : 100 + random.nextInt(1200);
            for (int i = 0; i < count; i++) {
                int x = random.nextInt(8192) - 4096;
                int y = random.nextInt(1024) - 512;
                int z = random.nextInt(8192) - 4096;
                long key = ChunkSectionBatch.sectionKey(x,y,z);
                reference.computeIfAbsent(key,k->new ArrayList<>()).add(i);
                batch.add(x,y,z,i,i);
            }
            assert batch.size()==count;
            assert batch.sections()==reference.size();
            List<Integer> expected = new ArrayList<>(count);
            for (List<Integer> section:reference.values()) expected.addAll(section);
            List<Integer> actual = new ArrayList<>(count);
            batch.drain((position,value)->{
                assert position==value.longValue();
                actual.add(value);
            });
            assert expected.equals(actual):"section order changed in round "+round;
            assert batch.isEmpty() && batch.sections()==0;
        }
        // A failed writer must not replay a partially processed batch.
        batch.add(-1,-64,-1,777,777);
        try { batch.drain((position,value)->{throw new IllegalStateException("intentional");}); }
        catch (IllegalStateException expected) { }
        assert batch.isEmpty();
        batch.add(-1,-64,-1,778,778);
        batch.drain((position,value)->{assert value==778;});
        System.out.println("ChunkSectionBatchIndexTest passed");
    }
}
