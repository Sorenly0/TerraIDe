import java.util.Random;
import ru.gravityforest.terrainmorph.core.RgbFilter;

/** Compare every selected output pixel against the original full-grid filter. */
public final class SparseRgbFilterTest {
    public static void main(String[] args) {
        Random random = new Random(747001);
        int checked = 0;
        for (int run = 0; run < 300; run++) {
            int h = 1 + random.nextInt(23), w = 1 + random.nextInt(23);
            int[][] rgb = new int[h][w], heights = new int[h][w];
            boolean[][] selected = new boolean[h][w];
            for (int y=0; y<h; y++) for(int x=0; x<w; x++) {
                rgb[y][x] = random.nextInt(7) == 0 ? -1 : random.nextInt(0x1000000);
                heights[y][x] = random.nextInt(23) - 11;
                selected[y][x] = random.nextInt(7) == 0;
            }
            RgbFilter.Grid grid = new RgbFilter.Grid(rgb,heights);
            int radius = 1 + random.nextInt(3), slope = random.nextInt(9);
            int strength = random.nextInt(101);
            boolean square = random.nextBoolean();
            for (RgbFilter.Operation operation : RgbFilter.Operation.values()) {
                int[][] expected = RgbFilter.apply(grid,operation,radius,strength,slope,square);
                int[][] actual = RgbFilter.applySelected(grid,operation,radius,strength,slope,square,selected);
                for (int y=0;y<h;y++) for(int x=0;x<w;x++) {
                    if (selected[y][x] && rgb[y][x]>=0) {
                        checked++;
                        if (expected[y][x] != actual[y][x]) throw new AssertionError(
                                "Mismatch at "+x+","+y+" run "+run+" op "+operation+
                                        " radius "+radius+" slope "+slope+" square "+square+
                                        " expected "+expected[y][x]+" actual "+actual[y][x]);
                    } else if (actual[y][x]!=rgb[y][x]) throw new AssertionError("Unselected cell changed");
                }
            }
        }
        if (checked<5000) throw new AssertionError("Coverage too low: "+checked);
        System.out.println("SparseRgbFilterTest OK ("+checked+" selected comparisons)");
    }
}
