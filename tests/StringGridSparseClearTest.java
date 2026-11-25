import ru.gravityforest.terrainmorph.core.StringGridWorkspace;
import java.util.Random;
import java.util.Arrays;

/** Random transitions between legacy dense writes and sparse layer captures. */
public final class StringGridSparseClearTest {
    public static void main(String[] args) {
        Random random = new Random(202611110757L);
        StringGridWorkspace dense = new StringGridWorkspace();
        StringGridWorkspace sparse = new StringGridWorkspace();
        int checked = 0;
        for (int trial = 0; trial < 32000; trial++) {
            int side = 1 + (trial % 89 == 0 ? random.nextInt(60) : (trial / 89) % 60);
            boolean full = trial % 37 == 0;
            int[] current = new int[side * side];
            int count = 0;
            boolean[] seen = new boolean[current.length];
            int requested = random.nextInt(side*side+1);
            for (int i=0;i<requested;i++) {
                int offset = random.nextInt(seen.length);
                if (!seen[offset]) {seen[offset] = true; current[count++] = offset;}
            }
            String[][] expected=dense.prepare(side,side);
            String[][] actual=full ? sparse.prepare(side,side)
                    : sparse.prepareTouched(side,side,current,count);
            if (!Arrays.deepEquals(expected,actual))
                throw new AssertionError("stale value at trial "+trial);
            if(full) {
                // Dense clients may populate any cell, including untracked ones.
                for(int i=0;i<side*side;i++) {
                    if(random.nextInt(4)==0) {
                        String value = "block:"+random.nextInt(35);
                        expected[i/side][i%side]=actual[i/side][i%side]=value;
                    }
                }
            } else {
                for(int i=0;i<count;i++) {
                    int offset=current[i];
                    String value="block:"+random.nextInt(35);
                    expected[offset/side][offset%side]=actual[offset/side][offset%side]=value;
                }
            }
            checked+=side*side;
        }
        System.out.println("StringGridSparseClearTest passed: 32000 layers, "+checked+" compared cells");
    }
}
