import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.RgbNeighborhoodKernel;

/** Compare the allocation-free implementation with the old per-voxel implementation. */
public final class RgbFilterOptimizationTest {
    private static int[][] oldNeighborhood(RgbFilter.Grid grid, RgbFilter.Operation op,
                                            int radius, int strength, int slope, boolean square) {
        int[][] input = grid.rgb();
        int[][] result = RgbFilter.copy(input);
        double sigma = Math.max(0.8, radius * 0.8);
        for (int y = 0; y < grid.height(); y++) for (int x = 0; x < grid.width(); x++) {
            if (grid.rgb()[y][x] < 0) continue;
            List<Integer> neighbors = new ArrayList<>();
            double r = 0, g = 0, b = 0, sum = 0;
            for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++) {
                if (!square && dx * dx + dy * dy > radius * radius) continue;
                int py = y + dy, px = x + dx;
                if (py < 0 || px < 0 || py >= grid.height() || px >= grid.width()
                        || grid.rgb()[py][px] < 0
                        || Math.abs(grid.heights()[py][px] - grid.heights()[y][x]) > slope) continue;
                int rgb = input[py][px];
                neighbors.add(rgb);
                double w = op == RgbFilter.Operation.GAUSSIAN
                        ? Math.exp(-(dx * dx + dy * dy) / (2.0 * sigma * sigma)) : 1.0;
                r += ((rgb >> 16) & 255) * w;
                g += ((rgb >> 8) & 255) * w;
                b += (rgb & 255) * w;
                sum += w;
            }
            if (neighbors.isEmpty()) continue;
            if (op == RgbFilter.Operation.MEDIAN) {
                int size = neighbors.size();
                int[] red = new int[size], green = new int[size], blue = new int[size];
                for (int k = 0; k < size; k++) {
                    int v = neighbors.get(k);
                    red[k] = (v >> 16) & 255;
                    green[k] = (v >> 8) & 255;
                    blue[k] = v & 255;
                }
                Arrays.sort(red); Arrays.sort(green); Arrays.sort(blue);
                result[y][x] = RgbFilter.pack(red[size / 2], green[size / 2], blue[size / 2]);
            } else {
                result[y][x] = RgbFilter.pack((int)Math.round(r / sum),
                        (int)Math.round(g / sum), (int)Math.round(b / sum));
            }
        }
        int[][] blended = RgbFilter.copy(input);
        for (int y = 0; y < grid.height(); y++) for (int x = 0; x < grid.width(); x++) {
            if (input[y][x] >= 0) blended[y][x] = RgbFilter.blend(input[y][x], result[y][x], strength / 100.0);
        }
        return blended;
    }

    public static void main(String[] args) {
        Random random = new Random(7725);
        // Alternate maximum-sized layers, thin slices and the general
        // slope-sensitive route. Include holes, ties and saturated channels.
        for(int t=0;t<480;t++) {
            int h=t%4==0?33:1+random.nextInt(35);
            int w=t%4==0?33:1+random.nextInt(35);
            int[][] colors=new int[h][w],heights=new int[h][w];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                colors[y][x]=switch(random.nextInt(7)){
                    case 0 -> -1;
                    case 1 -> 0xffffff;
                    case 2 -> 0;
                    default -> random.nextInt(1<<24);
                };
                heights[y][x]=t%3==0?0:random.nextInt(3)-1;
            }
            int radius=2+(t%2),strength=t%5==0?100:random.nextInt(101);
            int slope=t%5==1?1:2;
            boolean square=(t&2)!=0;
            var grid=new RgbFilter.Grid(colors,heights);
            int[][] before=RgbFilter.copy(colors);
            int[][] expected=oldNeighborhood(grid,RgbFilter.Operation.MEAN,radius,strength,slope,square);
            int[][] actual=RgbFilter.apply(grid,RgbFilter.Operation.MEAN,radius,strength,slope,square);
            if(!Arrays.deepEquals(expected,actual))throw new AssertionError("mean row sums "+t);
            actual[0][0]=42;
            if(!Arrays.deepEquals(before,colors))throw new AssertionError("aliased input");
        }
        for (int t = 0; t < 260; t++) {
            int height = 1 + random.nextInt(19), width = 1 + random.nextInt(19);
            int[][] colors = new int[height][width], elevations = new int[height][width];
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                colors[y][x] = random.nextInt(6) == 0 ? -1 : random.nextInt(1 << 24);
                elevations[y][x] = random.nextInt(20) - 10;
            }
            RgbFilter.Grid grid = new RgbFilter.Grid(colors, elevations);
            for (RgbFilter.Operation operation : new RgbFilter.Operation[]{
                    RgbFilter.Operation.GAUSSIAN, RgbFilter.Operation.MEAN, RgbFilter.Operation.MEDIAN}) {
                int radius = 1 + random.nextInt(3);
                int slope = random.nextInt(9);
                int strength = random.nextInt(101);
                boolean square = random.nextBoolean();
                int[][] old = oldNeighborhood(grid, operation, radius, strength, slope, square);
                int[][] actual = RgbFilter.apply(grid, operation, radius, strength, slope, square);
                if (!Arrays.deepEquals(old, actual)) throw new AssertionError("Filter mismatch: " + operation
                        + " r=" + radius + " slope=" + slope + " square=" + square);
            }
        }
        for (int radius = 1; radius <= 3; radius++) for (boolean square : new boolean[]{false, true}) {
            for (boolean gaussian : new boolean[]{false, true}) {
                RgbNeighborhoodKernel kernel = RgbNeighborhoodKernel.of(radius, square, gaussian);
                int count = 0;
                for (int y = -radius; y <= radius; y++) for (int x = -radius; x <= radius; x++) {
                    if (!square && x*x+y*y > radius*radius) continue;
                    if (kernel.x(count) != x || kernel.y(count) != y) throw new AssertionError("Kernel order");
                    count++;
                }
                if (count != kernel.size() || kernel != RgbNeighborhoodKernel.of(radius, square, gaussian))
                    throw new AssertionError("Kernel cache mismatch");
            }
        }
        System.out.println("RgbFilterOptimizationTest OK");
    }
}
