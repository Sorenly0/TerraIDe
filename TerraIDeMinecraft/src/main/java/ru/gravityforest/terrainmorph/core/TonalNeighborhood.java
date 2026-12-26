package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;

/** Family-aware tonal neighborhood filters. All scratch data is local to a
 *  synchronous call; consecutive brush slices do not retain a pixel grid. */
public final class TonalNeighborhood {
    private TonalNeighborhood() { }

    // Each worker owns a bounded color-only memo. No grids, family names
    // or world references survive a dense pass.
    private static final ThreadLocal<RgbLabMemo> DENSE_COLORS=ThreadLocal.withInitial(RgbLabMemo::new);

    public enum Mode { MEDIAN, GAUSSIAN, ERODE, DILATE, OPEN, CLOSE }

    /** Immutable, shared offsets and Gaussian weights in the original scan order. */
    private static final class Kernel {
        final int[] dx, dy;
        final double[] weights;
        Kernel(int radius, boolean square) {
            int max = (2 * radius + 1) * (2 * radius + 1);
            int[] x = new int[max], y = new int[max];
            double[] w = new double[max];
            double sigma = Math.max(0.8, radius * 0.8);
            int count = 0;
            for (int oy = -radius; oy <= radius; oy++) {
                for (int ox = -radius; ox <= radius; ox++) {
                    if (!square && ox * ox + oy * oy > radius * radius) continue;
                    x[count] = ox;
                    y[count] = oy;
                    w[count] = Math.exp(-(ox * ox + oy * oy) / (2 * sigma * sigma));
                    count++;
                }
            }
            dx = Arrays.copyOf(x, count);
            dy = Arrays.copyOf(y, count);
            weights = Arrays.copyOf(w, count);
        }
    }

    private static final Kernel[][] KERNELS = new Kernel[4][2];
    static {
        for (int radius = 0; radius <= 3; radius++) {
            KERNELS[radius][0] = new Kernel(radius, false);
            KERNELS[radius][1] = new Kernel(radius, true);
        }
    }
    private static Kernel kernel(int radius, boolean square) {
        if (radius < 0) return null;
        return radius <= 3 ? KERNELS[radius][square ? 1 : 0] : new Kernel(radius, square);
    }

    public static int[][] apply(RgbFilter.Grid grid, String[][] families, Mode mode,
                                int radius, int slope, int strength) {
        return apply(grid, families, mode, radius, slope, strength, false);
    }

    public static int[][] apply(RgbFilter.Grid grid, String[][] families, Mode mode,
                                int radius, int slope, int strength, boolean square) {
        return applyInternal(grid,families,mode,radius,slope,strength,square,true);
    }
    public static int[][] applySequential(RgbFilter.Grid grid,String[][] families,Mode mode,
                                            int radius,int slope,int strength,boolean square) {
        return applyInternal(grid,families,mode,radius,slope,strength,square,false);
    }
    private static int[][] applyInternal(RgbFilter.Grid grid,String[][] families,Mode mode,
                                         int radius,int slope,int strength,boolean square,boolean parallel) {
        if (families.length != grid.height()) throw new IllegalArgumentException("Height mismatch");
        for (int i = 0; i < families.length; i++) {
            if (families[i].length != grid.width()) throw new IllegalArgumentException("Width mismatch");
        }
        // Converting sRGB to Lab is considerably more expensive than reading a
        // sample. Preserve each conversion for both filtering and output blend.
        ColorScience.Lab[][] labs = new ColorScience.Lab[grid.height()][grid.width()];
        double[][] lightness = new double[grid.height()][grid.width()];
        FilterComputePool.rows(grid.height(),(long)grid.width()*48,parallel,(from,to)->{
        RgbLabMemo colors=DENSE_COLORS.get();
        for (int y = from; y < to; y++) for (int x = 0; x < grid.width(); x++) {
            if (grid.rgb()[y][x] < 0) {
                lightness[y][x] = Double.NaN;
            } else {
                ColorScience.Lab lab = colors.get(grid.rgb()[y][x]);
                labs[y][x] = lab;
                lightness[y][x] = lab.l();
            }
        }
        });
        Kernel offsets = kernel(radius, square);
        // The last stage is consumed only once. Convert each result directly
        // to RGB instead of allocating and rereading a full lightness matrix.
        double[][] source = switch (mode) {
            case OPEN -> operation(grid,families,lightness,Mode.ERODE,slope,offsets,parallel);
            case CLOSE -> operation(grid,families,lightness,Mode.DILATE,slope,offsets,parallel);
            default -> lightness;
        };
        Mode last=mode==Mode.OPEN?Mode.DILATE:mode==Mode.CLOSE?Mode.ERODE:mode;
        int[][] output = new int[grid.height()][grid.width()];
        double alpha = Math.max(0, Math.min(100, strength)) / 100.0;
        int work=48+(offsets==null?0:offsets.dx.length*(last==Mode.MEDIAN?2:1));
        FilterComputePool.rows(grid.height(),(long)grid.width()*work,parallel,(from,to)->{
            double[] samples=last==Mode.MEDIAN && offsets!=null?new double[offsets.dx.length]:null;
            for(int y=from;y<to;y++)for(int x=0;x<grid.width();x++){
                ColorScience.Lab color=labs[y][x];
                if(color==null){output[y][x]=-1;continue;}
                double filtered=operationPixel(grid,families,source,x,y,last,slope,offsets,samples);
                double value=color.l()+(filtered-color.l())*alpha;
                output[y][x]=ColorScience.fromLab(new ColorScience.Lab(value,color.a(),color.b()));
            }
        });
        return output;
    }

    /** Reusable tonal lightness and OPEN/CLOSE buffers for one server-side
     * stroke. All entries are refreshed or checked by a generation stamp. */
    public static final class SelectedWorkspace {
        private int height, width, generation;
        private double[][] lightness;
        private ColorScience.Lab[][] labs;
        private double[][] first;
        private int[][] visited;
        private double[] medianSamples = new double[0];
        private int[] previousSamples = new int[0];
        private int previousSampleCount;
        private boolean sparseSamplesReady;
        // A terrain stroke repeatedly samples the same limited palette of
        // block colors. Converting RGB -> Lab requires pow/cbrt and objects;
        // a bounded, stroke-local direct mapped cache avoids that work on
        // repeated colors without retaining any world/block references.
        private final RgbLabMemo colors = new RgbLabMemo();

        private void prepare(int h, int w, boolean twoStage, int sampleCount) {
            if (lightness == null || h != height || w != width) {
                height = h;
                width = w;
                // A round brush repeatedly alternates small and large
                // slices. Keep capacity, but invalidate old linear offsets.
                if (lightness == null || lightness.length < h || lightness[0].length < w) {
                    lightness = new double[h][w];
                    labs = new ColorScience.Lab[h][w];
                    first = null;
                    visited = null;
                    generation = 0;
                }
                previousSampleCount = 0;
                sparseSamplesReady = false;
            }
            if (twoStage) {
                if (first == null) {
                    first = new double[lightness.length][lightness[0].length];
                    visited = new int[lightness.length][lightness[0].length];
                }
                if (++generation == 0) {
                    for (int[] row : visited) Arrays.fill(row, 0);
                    generation = 1;
                }
            }
            if (medianSamples.length < sampleCount) medianSamples = new double[sampleCount];
        }

        /** Refresh only the samples whose Lab values were present in the previous slice.
         * The borrowed source offsets must be copied before its scanner reuses them. */
        private void beginSparseSamples(int[] current, int count) {
            if (!sparseSamplesReady || previousSampleCount * 2 >= height * width) {
                for(int y=0;y<height;y++) {
                    Arrays.fill(lightness[y],0,width,Double.NaN);
                    Arrays.fill(labs[y],0,width,null);
                }
            } else {
                for (int i = 0; i < previousSampleCount; i++) {
                    int offset = previousSamples[i];
                    lightness[offset / width][offset % width] = Double.NaN;
                    labs[offset / width][offset % width] = null;
                }
            }
            if (previousSamples.length < count)
                previousSamples = new int[Math.max(count, previousSamples.length * 2 + 8)];
            System.arraycopy(current,0,previousSamples,0,count);
            previousSampleCount = count;
            sparseSamplesReady = true;
        }
    }

    /**
     * Computes the exact tonal result at new brush destinations. Other cells
     * retain their original RGB and remain available as neighborhood samples.
     */
    public static int[][] applySelected(RgbFilter.Grid grid, String[][] families, Mode mode,
                                        int radius, int slope, int strength, boolean square,
                                        boolean[][] selected) {
        if (families.length != grid.height() || selected.length != grid.height())
            throw new IllegalArgumentException("Height mismatch");
        for (int row = 0; row < grid.height(); row++)
            if (families[row].length != grid.width() || selected[row].length != grid.width())
                throw new IllegalArgumentException("Width mismatch");
        int[][] output = RgbFilter.copy(grid.rgb());
        applySelectedInto(grid, families, mode, radius, slope, strength, square, selected, output);
        return output;
    }

    /** Stroke-only overload: output is written only for selected valid cells.
     * Nonselected entries may contain values left over from previous layers. */
    public static void applySelectedInto(RgbFilter.Grid grid, String[][] families, Mode mode,
                                         int radius, int slope, int strength, boolean square,
                                         boolean[][] selected, int[][] output) {
        applySelectedInto(grid, families, mode, radius, slope, strength, square,
                selected, output, null);
    }

    /** Caller-owned workspace must not be shared across concurrent strokes. */
    public static void applySelectedInto(RgbFilter.Grid grid, String[][] families, Mode mode,
                                         int radius, int slope, int strength, boolean square,
                                         boolean[][] selected, int[][] output, SelectedWorkspace workspace) {
        applySelectedInternal(grid,families,mode,radius,slope,strength,square,
                selected,null,0,null,0,output,workspace);
    }

    /** Traverse a compact destination list, but compute lightness from the
     * complete dependency grid. Reuses the same first-stage scratch. */
    public static void applySelectedOffsetsInto(RgbFilter.Grid grid, String[][] families, Mode mode,
                                                int radius, int slope, int strength, boolean square,
                                                int[] offsets, int count, int[][] output,
                                                SelectedWorkspace workspace) {
        applySelectedInternal(grid,families,mode,radius,slope,strength,square,
                null,offsets,count,null,0,output,workspace);
    }

    /** Stroke-local sparse input and output: neither scan the full square nor
     * perform Lab conversions for pixels excluded from the capture plan. */
    public static void applySelectedSampleOffsetsInto(RgbFilter.Grid grid, String[][] families, Mode mode,
                                                      int radius, int slope, int strength, boolean square,
                                                      int[] targets, int targetCount,
                                                      int[] samples, int sampleCount,
                                                      int[][] output, SelectedWorkspace workspace) {
        if (samples == null || sampleCount < 0 || sampleCount > samples.length)
            throw new IllegalArgumentException("Sample offsets mismatch");
        applySelectedInternal(grid,families,mode,radius,slope,strength,square,
                null,targets,targetCount,samples,sampleCount,output,workspace);
    }

    private static void applySelectedInternal(RgbFilter.Grid grid, String[][] families, Mode mode,
                                              int radius, int slope, int strength, boolean square,
                                              boolean[][] selected, int[] targetOffsets, int targetCount,
                                              int[] sampleOffsets, int sampleCount,
                                              int[][] output, SelectedWorkspace workspace) {
        if (families.length != grid.height() || selected != null && selected.length != grid.height()
                || output.length != grid.height())
            throw new IllegalArgumentException("Height mismatch");
        for (int row = 0; row < grid.height(); row++)
            if (families[row].length != grid.width()
                    || selected != null && selected[row].length != grid.width()
                    || output[row].length != grid.width())
                throw new IllegalArgumentException("Width mismatch");
        if (selected == null && (targetOffsets == null || targetCount < 0
                || targetCount > targetOffsets.length))
            throw new IllegalArgumentException("Target count mismatch");
        int height = grid.height(), width = grid.width();
        Kernel offsets = kernel(radius, square);
        boolean twoStage = mode == Mode.OPEN || mode == Mode.CLOSE;
        if (workspace != null)
            workspace.prepare(height, width, twoStage, offsets == null ? 0 : offsets.dx.length);
        double[][] lightness = workspace == null ? new double[height][width] : workspace.lightness;
        ColorScience.Lab[][] selectedLabs = workspace == null
                ? new ColorScience.Lab[height][width] : workspace.labs;
        boolean sparseSamples = workspace != null && sampleOffsets != null;
        if (sparseSamples) workspace.beginSparseSamples(sampleOffsets,sampleCount);
        else if (workspace != null) workspace.sparseSamplesReady = false;
        int sampleLimit = sparseSamples ? sampleCount : height * width;
        for (int index = 0; index < sampleLimit; index++) {
            int offset = sparseSamples ? sampleOffsets[index] : index;
            int y = offset / width, x = offset % width;
            if (y < 0 || y >= height) throw new IllegalArgumentException("Sample offset out of bounds");
            int rgb = grid.rgb()[y][x];
            if (rgb < 0) {
                lightness[y][x] = Double.NaN;
                selectedLabs[y][x] = null;
            } else {
                ColorScience.Lab lab = workspace == null
                        ? ColorScience.toLab(rgb) : workspace.colors.get(rgb);
                lightness[y][x] = lab.l();
                selectedLabs[y][x] = selected == null || selected[y][x] ? lab : null;
            }
        }
        double[][] first = !twoStage ? null : workspace == null
                ? new double[height][width] : workspace.first;
        boolean[][] firstReady = twoStage && workspace == null ? new boolean[height][width] : null;
        int[][] stamps = twoStage && workspace != null ? workspace.visited : null;
        int stamp = stamps == null ? 0 : workspace.generation;
        Mode firstMode = mode == Mode.OPEN ? Mode.ERODE : Mode.DILATE;
        Mode secondMode = mode == Mode.OPEN ? Mode.DILATE : Mode.ERODE;
        double[] samples = workspace == null ? new double[offsets == null ? 0 : offsets.dx.length]
                : workspace.medianSamples;
        double alpha = Math.max(0, Math.min(100, strength)) / 100.0;
        int limit = targetOffsets == null ? height * width : targetCount;
        // Lab memoization and the first-stage halo remain server-owned.
        // Once the lightness matrix is ready, independent destinations may
        // use stripe-local median scratch without sharing mutable state.
        if(!twoStage && offsets!=null && FilterComputePool.trySelected(limit,
                (long)offsets.dx.length*(mode==Mode.MEDIAN?2:1)+16,targetOffsets,(from,to)->{
            double[] local=new double[offsets.dx.length];
            for(int index=from;index<to;index++){
                int offset=targetOffsets==null?index:targetOffsets[index];
                int y=offset/width,x=offset%width;
                if(y<0||y>=height)continue;
                ColorScience.Lab base=selectedLabs[y][x];
                if(base==null)continue;
                double filtered=operationPixel(grid,families,lightness,x,y,mode,slope,offsets,local);
                double value=base.l()+(filtered-base.l())*alpha;
                output[y][x]=ColorScience.fromLab(new ColorScience.Lab(value,base.a(),base.b()));
            }
        }))return;
        for (int index = 0; index < limit; index++) {
            int offset = targetOffsets == null ? index : targetOffsets[index];
            int y = offset / width, x = offset % width;
            if (y < 0 || y >= height) continue;
            ColorScience.Lab base = selectedLabs[y][x];
            if (base == null) continue;
            double filtered;
            if (twoStage) {
                // First-stage tonal results are calculated only for the
                // neighborhood touched by selected second-stage destinations.
                for (int i = 0; i < offsets.dx.length; i++) {
                    int px = x + offsets.dx[i], py = y + offsets.dy[i];
                    if (px < 0 || py < 0 || px >= width || py >= height) continue;
                    if (stamps != null ? stamps[py][px] != stamp : !firstReady[py][px]) {
                        first[py][px] = operationPixel(grid, families, lightness,
                                px, py, firstMode, slope, offsets, samples);
                        if (stamps != null) stamps[py][px] = stamp;
                        else firstReady[py][px] = true;
                    }
                }
                // Includes the center: all second-stage reads have been prepared.
                filtered = operationPixel(grid, families, first, x, y,
                        secondMode, slope, offsets, samples);
            } else filtered = operationPixel(grid, families, lightness, x, y,
                    mode, slope, offsets, samples);
            double value = base.l() + (filtered - base.l()) * alpha;
            output[y][x] = ColorScience.fromLab(new ColorScience.Lab(value, base.a(), base.b()));
        }
    }

    private static double operationPixel(RgbFilter.Grid grid, String[][] families, double[][] source,
                                         int x, int y, Mode mode, int slope, Kernel offsets,
                                         double[] samples) {
        double original = source[y][x];
        if (Double.isNaN(original)) return Double.NaN;
        String baseFamily = families[y][x];
        if (baseFamily == null || offsets == null) return original;
        int count = 0;
        double weighted = 0, weightSum = 0;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        int baseHeight = grid.heights()[y][x];
        for (int i = 0; i < offsets.dx.length; i++) {
            int px = x + offsets.dx[i], py = y + offsets.dy[i];
            if (px < 0 || py < 0 || px >= grid.width() || py >= grid.height()) continue;
            double candidate = source[py][px];
            if (Double.isNaN(candidate) || !baseFamily.equals(families[py][px])
                    || Math.abs(grid.heights()[py][px] - baseHeight) > slope) continue;
            switch (mode) {
                case MEDIAN -> samples[count] = candidate;
                case ERODE, OPEN -> min = Math.min(min, candidate);
                case DILATE, CLOSE -> max = Math.max(max, candidate);
                default -> {
                    double weight = offsets.weights[i];
                    weighted += weight * candidate;
                    weightSum += weight;
                }
            }
            count++;
        }
        if (count == 0) return original;
        return switch (mode) {
            case MEDIAN -> {
                Arrays.sort(samples, 0, count);
                yield samples[count / 2];
            }
            case ERODE, OPEN -> min;
            case DILATE, CLOSE -> max;
            default -> weighted / weightSum;
        };
    }

    private static double[][] operation(RgbFilter.Grid grid,String[][] family,double[][] source,
                                        Mode mode,int slope,Kernel offsets,boolean parallel) {
        int height=grid.height(),width=grid.width();
        double[][] result=new double[height][width];
        FilterComputePool.rows(height,(long)width*(offsets==null?1:offsets.dx.length)*(mode==Mode.MEDIAN?2:1),
                parallel,(from,to)->{
            double[] samples=mode==Mode.MEDIAN&&offsets!=null?new double[offsets.dx.length]:null;
            for(int y=from;y<to;y++)for(int x=0;x<width;x++)
                result[y][x]=operationPixel(grid,family,source,x,y,mode,slope,offsets,samples);
        });
        return result;
    }
}
