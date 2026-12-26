package ru.gravityforest.terrainmorph.core;

/** Precomputed, immutable sample offsets for the three supported RGB neighborhoods.
 *  The same small set of kernel shapes is shared by all brush slices. */
public final class RgbNeighborhoodKernel {
    private static final RgbNeighborhoodKernel[][][] CACHE = new RgbNeighborhoodKernel[4][2][2];

    static {
        for (int radius = 1; radius <= 3; radius++) {
            for (int shape = 0; shape < 2; shape++) {
                for (int gaussian = 0; gaussian < 2; gaussian++) {
                    CACHE[radius][shape][gaussian] = create(radius, shape == 1, gaussian == 1);
                }
            }
        }
    }

    private final int[] dx;
    private final int[] dy;
    private final double[] weights;
    private final int radius;
    private final int[] halfWidths, centers;

    private RgbNeighborhoodKernel(int[] dx, int[] dy, double[] weights) {
        this.dx = dx;
        this.dy = dy;
        this.weights = weights;
        radius=dy[dy.length-1];
        halfWidths=new int[2*radius+1];
        centers=new int[2*radius+1];
        for(int i=0;i<dx.length;i++) {
            int row=dy[i]+radius;
            if(dx[i]==0)centers[row]=i;
            halfWidths[row]=dx[i];
        }
    }

    public static RgbNeighborhoodKernel of(int radius, boolean square, boolean gaussian) {
        if (radius < 1 || radius > 3) throw new IllegalArgumentException("Kernel radius must be 1..3");
        return CACHE[radius][square ? 1 : 0][gaussian ? 1 : 0];
    }

    private static RgbNeighborhoodKernel create(int radius, boolean square, boolean gaussian) {
        int max = (2 * radius + 1) * (2 * radius + 1);
        int[] x = new int[max], y = new int[max];
        double[] weights = new double[max];
        double sigma = Math.max(0.8, radius * 0.8);
        int size = 0;
        for (int offsetY = -radius; offsetY <= radius; offsetY++) {
            for (int offsetX = -radius; offsetX <= radius; offsetX++) {
                int d2 = offsetX * offsetX + offsetY * offsetY;
                if (!square && d2 > radius * radius) continue;
                x[size] = offsetX;
                y[size] = offsetY;
                weights[size] = gaussian ? Math.exp(-d2 / (2.0 * sigma * sigma)) : 1.0;
                size++;
            }
        }
        return new RgbNeighborhoodKernel(java.util.Arrays.copyOf(x, size),
                java.util.Arrays.copyOf(y, size), java.util.Arrays.copyOf(weights, size));
    }

    public int size() { return dx.length; }
    int radius() { return radius; }
    int halfWidth(int row) { return halfWidths[row]; }
    int center(int row) { return centers[row]; }
    public int x(int index) { return dx[index]; }
    public int y(int index) { return dy[index]; }
    public double weight(int index) { return weights[index]; }
}
