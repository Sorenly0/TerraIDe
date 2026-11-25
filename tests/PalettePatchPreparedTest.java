import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.PalettePatchPreview;

/** Prepared palette must reproduce the old public picker, including 0%, null and ties. */
public final class PalettePatchPreparedTest {
    public static void main(String[] args) {
        Random random = new Random(0x12345678);
        String[] terrains = {"ground", "cliff", "shore", "custom"};
        int sampled = 0;
        for (int count : new int[]{0, 1, 2, 8, 24, 96}) {
            for (int run = 0; run < 12; run++) {
                List<Integer> shares = new ArrayList<>();
                for (int i=0; i<count; i++) shares.add(random.nextInt(9)==0 ? null : random.nextInt(14));
                int seed=random.nextInt();
                int patch=1+random.nextInt(45);
                String terrain=terrains[random.nextInt(terrains.length)];
                PalettePatchPreview.Prepared fast = PalettePatchPreview.prepare(shares,patch,seed,terrain);
                for (int j=0; j<256; j++) {
                    int x=random.nextInt(8192)-4096;
                    int z=random.nextInt(8192)-4096;
                    int legacy=PalettePatchPreview.pick(x,z,shares,patch,seed,terrain);
                    if (legacy != fast.pick(x,z))
                        throw new AssertionError("Mismatch count="+count+" x="+x+" z="+z);
                    sampled++;
                }
            }
        }
        PalettePatchPreview.Prepared empty = PalettePatchPreview.prepare(null,8,1,"ground");
        assert empty.pick(1,2) == -1;
        System.out.println("PalettePatchPreparedTest passed ("+sampled+" exact selections)");
    }
}
