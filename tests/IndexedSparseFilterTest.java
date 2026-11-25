import java.util.Random;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;

/** Randomized regressions for row-major paint-offset traversal. */
public final class IndexedSparseFilterTest {
    public static void main(String[] args) {
        Random random = new Random(756000391);
        RgbFilter.SelectedWorkspace rgbWorkspace = new RgbFilter.SelectedWorkspace();
        TonalNeighborhood.SelectedWorkspace tonalWorkspace = new TonalNeighborhood.SelectedWorkspace();
        int equalRgb = 0, equalTonal = 0, untouched = 0;
        for (int run = 0; run < 350; run++) {
            int height = 1 + random.nextInt(33), width = 1 + random.nextInt(33);
            int[][] colors = new int[height][width], heights = new int[height][width];
            String[][] families = new String[height][width];
            boolean[][] selected = new boolean[height][width];
            int[] offsets = new int[height * width];
            int count = 0;
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                colors[y][x] = random.nextInt(7) == 0 ? -1 : random.nextInt(0x1000000);
                heights[y][x] = random.nextInt(25) - 12;
                families[y][x] = random.nextInt(9) == 0 ? null : "family" + random.nextInt(6);
                if (random.nextInt(8) == 0) {
                    selected[y][x] = true;
                    offsets[count++] = y * width + x;
                }
            }
            RgbFilter.Grid grid = new RgbFilter.Grid(colors, heights);
            int radius = 1 + random.nextInt(3), slope = random.nextInt(9);
            int strength = random.nextInt(101);
            boolean square = random.nextBoolean();
            for (RgbFilter.Operation op : RgbFilter.Operation.values()) {
                int[][] legacy = new int[height][width], indexed = new int[height][width];
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                    legacy[y][x] = indexed[y][x] = 0xABBA;
                }
                RgbFilter.applySelectedInto(grid, op, radius, strength, slope, square,
                        selected, legacy, rgbWorkspace);
                RgbFilter.applySelectedOffsetsInto(grid, op, radius, strength, slope, square,
                        offsets, count, indexed, rgbWorkspace);
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                    if (legacy[y][x] != indexed[y][x])
                        throw new AssertionError("RGB mismatch run=" + run + " op=" + op + " at " + y + "," + x);
                    if (selected[y][x] && colors[y][x] >= 0) equalRgb++;
                    else untouched++;
                }
            }
            int tonalRadius = random.nextInt(4);
            for (TonalNeighborhood.Mode mode : TonalNeighborhood.Mode.values()) {
                int[][] legacy = new int[height][width], indexed = new int[height][width];
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                    legacy[y][x] = indexed[y][x] = 0xABCDEF;
                }
                TonalNeighborhood.applySelectedInto(grid, families, mode, tonalRadius, slope,
                        strength, square, selected, legacy, tonalWorkspace);
                TonalNeighborhood.applySelectedOffsetsInto(grid, families, mode, tonalRadius, slope,
                        strength, square, offsets, count, indexed, tonalWorkspace);
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                    if (legacy[y][x] != indexed[y][x])
                        throw new AssertionError("Tonal mismatch run=" + run + " mode=" + mode + " at " + y + "," + x);
                    if (selected[y][x] && colors[y][x] >= 0) equalTonal++;
                }
            }
        }
        if (equalRgb < 20000 || equalTonal < 10000 || untouched < 100000)
            throw new AssertionError("Test coverage too low");
        System.out.println("IndexedSparseFilterTest PASS: " + equalRgb + " RGB and "
                + equalTonal + " tonal comparisons, " + untouched + " untouched checks");
    }
}
