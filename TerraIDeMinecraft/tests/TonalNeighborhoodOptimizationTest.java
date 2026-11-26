import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;

/** Reference version of the pre-0.7.36 tonal filter vs. the new reusable kernel. */
public final class TonalNeighborhoodOptimizationTest {
    private static double[][] legacyPass(RgbFilter.Grid grid, String[][] families, double[][] source,
                                         TonalNeighborhood.Mode mode, int radius, int slope, boolean square) {
        double[][] result = new double[grid.height()][grid.width()];
        double sigma = Math.max(0.8, radius * 0.8);
        for (int y = 0; y < grid.height(); y++) for (int x = 0; x < grid.width(); x++) {
            if (Double.isNaN(source[y][x])) { result[y][x] = Double.NaN; continue; }
            List<Double> samples = new ArrayList<>();
            double weighted = 0, weightSum = 0;
            for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++) {
                if (!square && dx*dx + dy*dy > radius*radius) continue;
                int px = x + dx, py = y + dy;
                if (px < 0 || py < 0 || px >= grid.width() || py >= grid.height()) continue;
                if (Double.isNaN(source[py][px]) || families[y][x] == null
                        || !families[y][x].equals(families[py][px])) continue;
                if (Math.abs(grid.heights()[py][px] - grid.heights()[y][x]) > slope) continue;
                double w = Math.exp(-(dx*dx+dy*dy)/(2*sigma*sigma));
                weighted += w*source[py][px]; weightSum += w;
                samples.add(source[py][px]);
            }
            if (samples.isEmpty()) { result[y][x] = source[y][x]; continue; }
            Collections.sort(samples);
            result[y][x] = switch (mode) {
                case MEDIAN -> samples.get(samples.size()/2);
                case ERODE -> samples.get(0);
                case DILATE -> samples.get(samples.size()-1);
                default -> weighted/weightSum;
            };
        }
        return result;
    }
    private static int[][] legacy(RgbFilter.Grid grid, String[][] family, TonalNeighborhood.Mode mode,
                                   int radius, int slope, int strength, boolean square) {
        double[][] lightness = new double[grid.height()][grid.width()];
        for (int y = 0; y < grid.height(); y++) for (int x = 0; x < grid.width(); x++) {
            lightness[y][x] = grid.rgb()[y][x] < 0 ? Double.NaN
                    : ColorScience.toLab(grid.rgb()[y][x]).l();
        }
        double[][] filtered = switch (mode) {
            case OPEN -> legacyPass(grid, family,
                    legacyPass(grid, family, lightness, TonalNeighborhood.Mode.ERODE, radius, slope, square),
                    TonalNeighborhood.Mode.DILATE, radius, slope, square);
            case CLOSE -> legacyPass(grid, family,
                    legacyPass(grid, family, lightness, TonalNeighborhood.Mode.DILATE, radius, slope, square),
                    TonalNeighborhood.Mode.ERODE, radius, slope, square);
            default -> legacyPass(grid, family, lightness, mode, radius, slope, square);
        };
        int[][] output = new int[grid.height()][grid.width()];
        double alpha = Math.max(0, Math.min(100, strength))/100.0;
        for (int y = 0; y < grid.height(); y++) for (int x = 0; x < grid.width(); x++) {
            int rgb = grid.rgb()[y][x];
            if (rgb < 0) { output[y][x] = -1; continue; }
            ColorScience.Lab color = ColorScience.toLab(rgb);
            double value = color.l() + (filtered[y][x] - color.l())*alpha;
            output[y][x] = ColorScience.fromLab(new ColorScience.Lab(value, color.a(), color.b()));
        }
        return output;
    }
    public static void main(String[] args) {
        Random random = new Random(736);
        for (int t=0; t<300; t++) {
            int h = 1 + random.nextInt(22), w = 1 + random.nextInt(22);
            int[][] rgb = new int[h][w], heights = new int[h][w];
            String[][] families = new String[h][w];
            for (int y=0; y<h; y++) for (int x=0; x<w; x++) {
                rgb[y][x] = random.nextInt(7)==0 ? -1 : random.nextInt(0x1000000);
                heights[y][x] = random.nextInt(21)-10;
                families[y][x] = random.nextInt(9)==0 ? null : "family"+random.nextInt(5);
            }
            RgbFilter.Grid grid = new RgbFilter.Grid(rgb,heights);
            int radius = random.nextInt(4), slope = random.nextInt(10), strength=random.nextInt(101);
            boolean square = random.nextBoolean();
            for (TonalNeighborhood.Mode mode : TonalNeighborhood.Mode.values()) {
                int[][] reference = legacy(grid,families,mode,radius,slope,strength,square);
                int[][] optimized = TonalNeighborhood.apply(grid,families,mode,radius,slope,strength,square);
                if (!Arrays.deepEquals(reference, optimized)) throw new AssertionError(
                        "Mismatch " + mode + " r="+radius+" slope="+slope+" strength="+strength
                                +" square="+square+" case="+t);
            }
        }
        // Extending beyond the editor's 1..3 UI radius must remain correct.
        int[][] rgb={{0x123456,0x654321,0x221100}};
        RgbFilter.Grid grid=new RgbFilter.Grid(rgb,new int[1][3]);
        String[][] family={{"a","a","a"}};
        for (TonalNeighborhood.Mode mode: TonalNeighborhood.Mode.values()) {
            if (!Arrays.deepEquals(legacy(grid,family,mode,5,0,40,true),
                    TonalNeighborhood.apply(grid,family,mode,5,0,40,true)))
                throw new AssertionError("Wide radius " + mode);
        }
        System.out.println("TonalNeighborhoodOptimizationTest OK");
    }
}
