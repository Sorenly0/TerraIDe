import java.util.HashSet;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.SectionVoxelVisitSet;

/** Repeated nature-style clears must never retain stale coordinates. */
public final class SectionVoxelReuseTest {
    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3ffffff) << 38) | ((long) (z & 0x3ffffff) << 12)
                | (y & 0xfffL);
    }
    public static void main(String[] args) {
        SectionVoxelVisitSet visited = new SectionVoxelVisitSet();
        Random rng = new Random(0x761C0FFEL);
        HashSet<Long> reference = new HashSet<>();
        for (int cycle = 0; cycle < 240; cycle++) {
            reference.clear();
            for (int i = 0; i < 2800; i++) {
                // Dense sections, sparse sections, negatives and chunk edges.
                int x = (rng.nextInt(11) - 5) * 16 + rng.nextInt(16);
                int y = -64 + rng.nextInt(6) * 16 + rng.nextInt(16);
                int z = (rng.nextInt(11) - 5) * 16 + rng.nextInt(16);
                long key = pack(x,y,z);
                if (visited.contains(x,y,z) != reference.contains(key))
                    throw new AssertionError("stale lookup at cycle " + cycle);
                if (visited.add(x,y,z) != reference.add(key))
                    throw new AssertionError("duplicate at cycle " + cycle);
                if (visited.size() != reference.size())
                    throw new AssertionError("size mismatch");
            }
            visited.clear();
            if (visited.size() != 0 || visited.sectionCount() != 0)
                throw new AssertionError("clear failed");
        }
        System.out.println("SectionVoxelReuseTest passed");
    }
}
