import java.util.Random;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;

/** v0.7.49: cached sparse result must match a complete pass at EVERY target,
 * and must never overwrite or depend on stale, non-target entries. */
public final class SparseOutputReuseTest {
    public static void main(String[] args) {
        Random random = new Random(7491049L);
        int checkedRgb = 0, checkedTonal = 0, staleChecks = 0;
        RgbFilter.SelectedWorkspace rgbWorkspace = new RgbFilter.SelectedWorkspace();
        TonalNeighborhood.SelectedWorkspace tonalWorkspace = new TonalNeighborhood.SelectedWorkspace();
        for (int run = 0; run < 360; run++) {
            int h = 1 + random.nextInt(24), w = 1 + random.nextInt(24);
            int[][] rgb = new int[h][w], elevations = new int[h][w];
            int[][] reused = new int[h][w];
            String[][] families = new String[h][w];
            boolean[][] target = new boolean[h][w];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                rgb[y][x] = random.nextInt(8) == 0 ? -1 : random.nextInt(0x1000000);
                elevations[y][x] = random.nextInt(25) - 12;
                target[y][x] = random.nextInt(7) == 0;
                families[y][x] = random.nextInt(8) == 0 ? null : "f" + random.nextInt(4);
                reused[y][x] = 0x77777777;
            }
            RgbFilter.Grid grid = new RgbFilter.Grid(rgb, elevations);
            int radius = 1 + random.nextInt(3);
            int tonalRadius = random.nextInt(4);
            int slope = random.nextInt(9), strength = random.nextInt(101);
            boolean square = random.nextBoolean();
            for (RgbFilter.Operation op : RgbFilter.Operation.values()) {
                // Compare with the complete algorithm, including old sparse API.
                int[][] expected = RgbFilter.apply(grid, op, radius, strength, slope, square);
                int[][] previous = new int[h][w];
                for (int y = 0; y < h; y++) System.arraycopy(reused[y], 0, previous[y], 0, w);
                RgbFilter.applySelectedInto(grid, op, radius, strength, slope, square,
                        target, reused, rgbWorkspace);
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    if (target[y][x] && rgb[y][x] >= 0) {
                        if (reused[y][x] != expected[y][x]) throw new AssertionError(
                                "RGB run="+run+" op="+op+" x="+x+" y="+y);
                        checkedRgb++;
                    } else {
                        if (reused[y][x] != previous[y][x])
                            throw new AssertionError("RGB wrote an unselected cell");
                        staleChecks++;
                    }
                }
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
                    reused[y][x] = random.nextInt(); // hostile previous-layer contents
            }
            for (TonalNeighborhood.Mode mode : TonalNeighborhood.Mode.values()) {
                int[][] expected = TonalNeighborhood.apply(grid, families, mode, tonalRadius,
                        slope, strength, square);
                int[][] oldContents = new int[h][w];
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
                    oldContents[y][x] = reused[y][x] = random.nextInt();
                TonalNeighborhood.applySelectedInto(grid, families, mode, tonalRadius,
                        slope, strength, square, target, reused, tonalWorkspace);
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    if (target[y][x] && rgb[y][x] >= 0) {
                        if (reused[y][x] != expected[y][x]) throw new AssertionError(
                                "Tonal run="+run+" mode="+mode+" x="+x+" y="+y);
                        checkedTonal++;
                    } else {
                        if (reused[y][x] != oldContents[y][x])
                            throw new AssertionError("Tonal changed a non-target");
                        staleChecks++;
                    }
                }
            }
        }
        if (checkedRgb < 10000 || checkedTonal < 5000 || staleChecks < 10000)
            throw new AssertionError("Not enough comparisons");
        System.out.println("SparseOutputReuseTest OK: " + checkedRgb + " RGB, "
                + checkedTonal + " tonal targets, " + staleChecks + " stale checks");
    }
}
