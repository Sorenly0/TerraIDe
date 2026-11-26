import java.util.HashSet;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.NatureObservationKeys;

public final class NatureObservationKeysTest {
    public static void main(String[] args) {
        HashSet<Long> seen = new HashSet<>();
        for (int x = -50; x <= 50; x++) for(int z = -50; z <= 50; z++) {
            long key = NatureObservationKeys.column(x,z);
            if (!seen.add(key)) throw new AssertionError("collision at "+x+","+z);
        }
        Random random = new Random(7339);
        for (int i=0;i<100_000;i++) {
            int x=random.nextInt(60_000_001)-30_000_000;
            int z=random.nextInt(60_000_001)-30_000_000;
            long key=NatureObservationKeys.column(x,z);
            if ((int)(key>>32)!=x || (int)key!=z)
                throw new AssertionError("coordinate packing differs at "+x+","+z);
            int center=NatureObservationKeys.featureCenter(x);
            if (center!=Math.floorDiv(x,4)*4+2 || center-x< -1 || center-x>2)
                throw new AssertionError("4x4 feature center differs at "+x);
        }
        System.out.println("NatureObservationKeysTest OK (signed coordinates, 4x4 centers)");
    }
}
