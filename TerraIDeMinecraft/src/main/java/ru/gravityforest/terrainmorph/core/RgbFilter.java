package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;
import java.util.Locale;


public final class RgbFilter {
    private RgbFilter() { }

    public enum Operation {
        ERODE, DILATE, OPEN, CLOSE, MEDIAN, MEAN, GAUSSIAN,
        BRIGHTEN, DARKEN, CONTRAST, SATURATE, DESATURATE;

        public static Operation parse(String s) {
            return valueOf(s.toUpperCase(Locale.ROOT));
        }
    }

    
    public record Grid(int[][] rgb, int[][] heights) {
        public Grid {
            if (rgb.length == 0 || heights.length != rgb.length) throw new IllegalArgumentException("Height mismatch");
            int width = rgb[0].length;
            if (width == 0) throw new IllegalArgumentException("Empty grid");
            for (int row = 0; row < rgb.length; row++) {
                if (rgb[row].length != width || heights[row].length != width) {
                    throw new IllegalArgumentException("Ragged grid");
                }
            }
        }
        public int width() { return rgb[0].length; }
        public int height() { return rgb.length; }
    }

    public static int[][] apply(Grid grid,Operation op,int kernelRadius,int strength,int maxSlope) {
        return apply(grid,op,kernelRadius,strength,maxSlope,false);
    }
    public static int[][] apply(Grid grid, Operation op, int kernelRadius, int strength, int maxSlope, boolean square) {
        return applyInternal(grid,op,kernelRadius,strength,maxSlope,square,true);
    }

    public static int[][] applySequential(Grid grid, Operation op, int kernelRadius, int strength, int maxSlope, boolean square) {
        return applyInternal(grid,op,kernelRadius,strength,maxSlope,square,false);
    }

    private static int[][] applyInternal(Grid grid, Operation op, int kernelRadius, int strength, int maxSlope, boolean square, boolean parallel) {
        if (kernelRadius < 1 || kernelRadius > 3) throw new IllegalArgumentException("Kernel must be 1..3");
        if (strength < 0 || strength > 100 || maxSlope < 0 || maxSlope > 8) throw new IllegalArgumentException("Bad settings");
        int[][] input = grid.rgb();
        if (strength == 0) return copy(input);
        if (op == Operation.MEAN && kernelRadius >= 2 && grid.width() <= MAX_SIDE && grid.height() <= MAX_SIDE
                && withinSlope(grid,maxSlope))
            return meanLayer(input,kernelRadius,square,strength);
        int[][] computed = switch (op) {
            case ERODE, DILATE -> morphology(grid, input, kernelRadius, maxSlope, op == Operation.DILATE, square,parallel);
            case OPEN -> morphology(grid, morphology(grid, input, kernelRadius, maxSlope, false, square,parallel), kernelRadius, maxSlope, true, square,parallel);
            case CLOSE -> morphology(grid, morphology(grid, input, kernelRadius, maxSlope, true, square,parallel), kernelRadius, maxSlope, false, square,parallel);
            case MEDIAN, MEAN, GAUSSIAN -> neighborhood(grid, input, op, kernelRadius, maxSlope, square,parallel);
            case BRIGHTEN, DARKEN, CONTRAST, SATURATE, DESATURATE -> pointFilter(input, op);
        };
        // All operations above own their result. Blend into that same matrix
        // after both morphology passes and all worker stripes have finished.
        if (strength == 100) return computed;
        double alpha = strength / 100.0;
        for (int y = 0; y < grid.height(); y++) {
            for (int x = 0; x < grid.width(); x++) {
                if (input[y][x] >= 0) computed[y][x] = blend(input[y][x], computed[y][x], alpha);
            }
        }
        return computed;
    }

    // Volume slices have constant depth. A height map with a larger
    // range needs the original per-neighbor slope check.
    private static boolean withinSlope(Grid grid,int slope) {
        int low=grid.heights()[0][0],high=low;
        for(int[] row:grid.heights())for(int height:row) {
            low=Math.min(low,height);
            high=Math.max(high,height);
            if((long)high-low>slope)return false;
        }
        return true;
    }

    // One row of prefix sums for each active kernel row. A lane contains
    // at most 49*255 in a window or 33*255 in a row, safely below 65536.
    // Keep only numeric scratch, never an input matrix or world reference.
    private static final int MAX_SIDE=33, STRIDE=MAX_SIDE+1, WINDOW_ROWS=7;
    private static final ThreadLocal<long[]> MEAN_ROWS=ThreadLocal.withInitial(()->new long[WINDOW_ROWS*STRIDE]);

    private static int[][] meanLayer(int[][] input,int radius,boolean square,int strength) {
        int height=input.length,width=input[0].length;
        int[][] output=new int[height][width];
        long[] rows=MEAN_ROWS.get();
        double alpha=strength/100.0;
        for(int y=-radius;y<height;y++) {
            int next=y+radius;
            if(next<height) {
                int start=(next%WINDOW_ROWS)*STRIDE;
                long sum=0;
                for(int x=0;x<width;x++) {
                    int c=input[next][x];
                    if(c>=0)sum+= (1L<<48) | ((long)(c & 0xff0000)<<16)
                            | ((long)(c & 0xff00)<<8) | (c & 255);
                    rows[start+x+1]=sum;
                }
            }
            if(y<0)continue;
            int top=Math.max(0,y-radius),bottom=Math.min(height-1,y+radius);
            for(int x=0;x<width;x++) {
                int base=input[y][x];
                if(base<0) {output[y][x]=base;continue;}
                long sum=0;
                for(int py=top;py<=bottom;py++) {
                    int half=square?radius:halfWidth(radius,Math.abs(py-y));
                    int start=(py%WINDOW_ROWS)*STRIDE;
                    sum+=rows[start+Math.min(width,x+half+1)]-rows[start+Math.max(0,x-half)];
                }
                int n=(int)(sum>>>48); // The valid center is always included.
                int rgb=pack(((int)(sum>>>32 & 65535)+n/2)/n,
                        ((int)(sum>>>16 & 65535)+n/2)/n,((int)(sum & 65535)+n/2)/n);
                output[y][x]=strength==100?rgb:blend(base,rgb,alpha);
            }
        }
        return output;
    }

    // For integer circles of radius 1..3 all interior off-center
    // rows have half-width radius-1. The two poles are singletons.
    private static int halfWidth(int radius,int dy) {
        return dy==0?radius:dy==radius?0:radius-1;
    }

    
    /**
     * Exact RGB output at selected pixels, without evaluating expensive kernels
     * at the already-painted cells in a partially overlapping brush layer.
     * Unselected output pixels are copied through unchanged; all neighborhood
     * sampling still sees the FULL captured input grid.
     */
    public static int[][] applySelected(Grid grid, Operation op, int radius, int strength,
                                        int maxSlope, boolean square, boolean[][] targets) {
        if (radius < 1 || radius > 3) throw new IllegalArgumentException("Kernel must be 1..3");
        if (strength < 0 || strength > 100 || maxSlope < 0 || maxSlope > 8)
            throw new IllegalArgumentException("Bad settings");
        if (targets.length != grid.height()) throw new IllegalArgumentException("Target height mismatch");
        for (boolean[] row : targets) if (row.length != grid.width())
            throw new IllegalArgumentException("Target width mismatch");
        int[][] input = grid.rgb();
        int[][] result = copy(input);
        applySelectedInto(grid, op, radius, strength, maxSlope, square, targets, result);
        return result;
    }

    /** Per-stroke OPEN/CLOSE scratch. Stamp markers avoid clearing a full
     * boolean mask between overlapping brush layers. Not thread-safe. */
    public static final class SelectedWorkspace {
        private int[][] first;
        private int[][] visited;
        private int stamp;
        // MEDIAN processes a large number of adjacent pixels on each stroke.
        // Reuse the three channel-sorting buffers instead of allocating fresh
        // arrays for every captured layer (up to 33 layers per stamp).
        private int[] red = new int[0];
        private int[] green = new int[0];
        private int[] blue = new int[0];

        private void prepareMedian(int count) {
            if (red.length >= count) return;
            red = new int[count];
            green = new int[count];
            blue = new int[count];
        }

        private void prepare(int height, int width) {
            if (first == null || first.length < height || first[0].length < width) {
                first = new int[height][width];
                visited = new int[height][width];
                stamp = 0;
            }
            if (++stamp == 0) {
                for (int[] row : visited) Arrays.fill(row, 0);
                stamp = 1;
            }
        }
    }

    /**
     * Stroke-only sparse path. Writes EXACTLY the selected, valid cells into a
     * caller-owned matrix. Unselected entries are deliberately left untouched:
     * the caller must never read them. Avoids copying the entire input color
     * grid for every partially overlapping layer of the brush.
     */
    public static void applySelectedInto(Grid grid, Operation op, int radius, int strength,
                                         int maxSlope, boolean square, boolean[][] targets,
                                         int[][] result) {
        applySelectedInto(grid, op, radius, strength, maxSlope, square, targets, result, null);
    }

    /** Reuses two-stage morphology scratch across slices of one paint job. */
    public static void applySelectedInto(Grid grid, Operation op, int radius, int strength,
                                         int maxSlope, boolean square, boolean[][] targets,
                                         int[][] result, SelectedWorkspace workspace) {
        applySelectedInternal(grid,op,radius,strength,maxSlope,square,targets,null,0,result,workspace);
    }

    /** No boolean matrix or full-grid selection scan: consume only the paint
     * destinations produced by SurfaceSampler. Offsets are row-major; the
     * captured grid still supplies all neighborhood dependencies. */
    public static void applySelectedOffsetsInto(Grid grid, Operation op, int radius, int strength,
                                                int maxSlope, boolean square, int[] offsets,
                                                int count, int[][] result, SelectedWorkspace workspace) {
        applySelectedInternal(grid,op,radius,strength,maxSlope,square,null,offsets,count,result,workspace);
    }

    private static void applySelectedInternal(Grid grid, Operation op, int radius, int strength,
                                              int maxSlope, boolean square, boolean[][] targets,
                                              int[] offsets, int count, int[][] result,
                                              SelectedWorkspace workspace) {
        if (radius < 1 || radius > 3) throw new IllegalArgumentException("Kernel must be 1..3");
        if (strength < 0 || strength > 100 || maxSlope < 0 || maxSlope > 8)
            throw new IllegalArgumentException("Bad settings");
        if (result.length != grid.height() || targets != null && targets.length != grid.height())
            throw new IllegalArgumentException("Target/result height mismatch");
        if (targets == null && (offsets == null || count < 0 || count > offsets.length))
            throw new IllegalArgumentException("Target offset count mismatch");
        for (int y = 0; y < grid.height(); y++)
            if (result[y].length != grid.width() || targets != null && targets[y].length != grid.width())
                throw new IllegalArgumentException("Target/result width mismatch");
        int[][] input = grid.rgb();
        boolean twoStage = op == Operation.OPEN || op == Operation.CLOSE;
        if (twoStage && workspace != null) workspace.prepare(grid.height(), grid.width());
        int[][] first = !twoStage ? null : workspace == null
                ? new int[grid.height()][grid.width()] : workspace.first;
        boolean[][] firstReady = twoStage && workspace == null
                ? new boolean[grid.height()][grid.width()] : null;
        int[][] stamps = twoStage && workspace != null ? workspace.visited : null;
        int stamp = stamps == null ? 0 : workspace.stamp;
        RgbNeighborhoodKernel kernel = (op == Operation.MEDIAN || op == Operation.MEAN || op == Operation.GAUSSIAN)
                ? RgbNeighborhoodKernel.of(radius, square, op == Operation.GAUSSIAN) : null;
        if (op == Operation.MEDIAN && workspace != null) workspace.prepareMedian(kernel.size());
        int[] red = op == Operation.MEDIAN ? (workspace == null ? new int[kernel.size()] : workspace.red) : null;
        int[] green = op == Operation.MEDIAN ? (workspace == null ? new int[kernel.size()] : workspace.green) : null;
        int[] blue = op == Operation.MEDIAN ? (workspace == null ? new int[kernel.size()] : workspace.blue) : null;
        double alpha = strength / 100.0;
        int width = grid.width();
        int limit = offsets == null ? grid.height() * width : count;
        // OPEN/CLOSE builds a shared dependency halo lazily; keep that path
        // sequential. Other kernels write independent, unique destinations.
        if (!twoStage && kernel!=null && FilterComputePool.trySelected(limit,
                (long)kernel.size()*(op==Operation.MEDIAN?2:1),offsets,(from,to)->{
            int[] r=op==Operation.MEDIAN?new int[kernel.size()]:null;
            int[] g=op==Operation.MEDIAN?new int[kernel.size()]:null;
            int[] b=op==Operation.MEDIAN?new int[kernel.size()]:null;
            for(int index=from;index<to;index++){
                int offset=offsets==null?index:offsets[index];
                int y=offset/width,x=offset%width;
                if(y<0||y>=grid.height()||(offsets==null&&!targets[y][x])||input[y][x]<0)continue;
                result[y][x]=blend(input[y][x],neighborhoodPixel(grid,x,y,maxSlope,op,kernel,r,g,b),alpha);
            }
        }))return;
        for (int index = 0; index < limit; index++) {
            int offset = offsets == null ? index : offsets[index];
            int y = offset / width, x = offset % width;
            if (y < 0 || y >= grid.height() || (offsets == null && !targets[y][x])
                    || input[y][x] < 0) continue;
            int output;
            switch (op) {
                case ERODE, DILATE -> output = morphologyPixel(grid, input, x, y, radius,
                        maxSlope, op == Operation.DILATE, square);
                case OPEN, CLOSE -> {
                    boolean firstMax = op == Operation.CLOSE;
                    // Only prepare first-stage values which the second stage
                    // will read. Every first-stage value is computed once.
                    for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++) {
                        if (!square && dx * dx + dy * dy > radius * radius) continue;
                        int px = x + dx, py = y + dy;
                        if (!neighborAllowed(grid, x, y, px, py, maxSlope)) continue;
                        if (stamps != null ? stamps[py][px] != stamp : !firstReady[py][px]) {
                            first[py][px] = morphologyPixel(grid, input, px, py, radius,
                                    maxSlope, firstMax, square);
                            if (stamps != null) stamps[py][px] = stamp;
                            else firstReady[py][px] = true;
                        }
                    }
                    output = morphologyPixel(grid, first, x, y, radius, maxSlope, !firstMax, square);
                }
                case MEDIAN, MEAN, GAUSSIAN -> output = neighborhoodPixel(grid, x, y,
                        maxSlope, op, kernel, red, green, blue);
                default -> output = pointPixel(input[y][x], op);
            }
            result[y][x] = blend(input[y][x], output, alpha);
        }
    }

    private static int morphologyPixel(Grid grid, int[][] values, int x, int y,
                                       int radius, int slope, boolean max, boolean square) {
        int winner = values[y][x];
        double luminosity = luma(winner);
        int baseHeight=grid.heights()[y][x];
        int bottom=Math.min(grid.height()-1,y+radius);
        for(int py=Math.max(0,y-radius);py<=bottom;py++) {
            int half=square?radius:halfWidth(radius,Math.abs(py-y));
            int right=Math.min(grid.width()-1,x+half);
            int[] colors=grid.rgb()[py],heights=grid.heights()[py],row=values[py];
            for(int px=Math.max(0,x-half);px<=right;px++) {
                if(colors[px]<0 || Math.abs(heights[px]-baseHeight)>slope)continue;
                int color=row[px];
                if(color==winner)continue;
                double candidate=luma(color);
                if(max ? candidate>luminosity : candidate<luminosity) {
                    luminosity=candidate;
                    winner=color;
                }
            }
        }
        return winner;
    }

    /** Upper median (index n/2), identical to Arrays.sort()[n/2].
     *  Only the required order statistic is selected; adjacent painted cells
     *  no longer sort 3 entire 49-value channels when the neighborhood varies.
     */
    private static int medianChannel(int[] channel, int count) {
        int target = count >>> 1;
        if (count <= 9) {
            Arrays.sort(channel,0,count);
            return channel[target];
        }
        int lo = 0, hi = count - 1;
        while (lo < hi) {
            // A three-way partition deals efficiently with repeated channel
            // values (stone, soil and large flat-color areas).
            int pivot = channel[(lo + hi) >>> 1];
            int lt = lo, i = lo, gt = hi;
            while (i <= gt) {
                int value = channel[i];
                if (value < pivot) {
                    channel[i] = channel[lt];
                    channel[lt++] = value;
                    i++;
                } else if (value > pivot) {
                    channel[i] = channel[gt];
                    channel[gt--] = value;
                } else i++;
            }
            if (target < lt) hi = lt - 1;
            else if (target > gt) lo = gt + 1;
            else return pivot;
        }
        return channel[lo];
    }

    private static int neighborhoodPixel(Grid grid, int x, int y, int slope,
                                         Operation op, RgbNeighborhoodKernel kernel,
                                         int[] red, int[] green, int[] blue) {
        int[][] sourceColors = grid.rgb(), heights = grid.heights();
        int baseHeight = heights[y][x], count = 0;
        int firstRgb = -1;
        boolean uniform = true;
        double r = 0, g = 0, b = 0, sum = 0;
        // Clip each row once. The offset into weights still includes skipped
        // samples and clipped columns, preserving Gaussian accumulation order.
        int radius=kernel.radius(),bottom=Math.min(grid.height()-1,y+radius);
        for(int py=Math.max(0,y-radius);py<=bottom;py++) {
            int row=py-y+radius,half=kernel.halfWidth(row);
            int right=Math.min(grid.width()-1,x+half);
            int center=kernel.center(row)-x;
            int[] colors=sourceColors[py],levels=heights[py];
            for(int px=Math.max(0,x-half);px<=right;px++) {
                int value=colors[px];
                if(value<0 || Math.abs(levels[px]-baseHeight)>slope)continue;
                if(op==Operation.MEDIAN) {
                    if(count==0)firstRgb=value;
                    else if(firstRgb!=value)uniform=false;
                    red[count]=(value>>16)&255;
                    green[count]=(value>>8)&255;
                    blue[count]=value&255;
                } else {
                    double weight=kernel.weight(center+px);
                    r+=((value>>16)&255)*weight;
                    g+=((value>>8)&255)*weight;
                    b+=(value&255)*weight;
                    sum+=weight;
                }
                count++;
            }
        }
        if (count == 0) return sourceColors[y][x];
        if (op == Operation.MEDIAN) {
            if (uniform) return firstRgb;
            return pack(medianChannel(red,count), medianChannel(green,count),
                    medianChannel(blue,count));
        }
        return pack((int)Math.round(r / sum), (int)Math.round(g / sum), (int)Math.round(b / sum));
    }

    private static int pointPixel(int rgb, Operation op) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        double lum = luma(rgb);
        return switch (op) {
            case BRIGHTEN -> pack(r + 30, g + 30, b + 30);
            case DARKEN -> pack(r - 30, g - 30, b - 30);
            case CONTRAST -> pack((int)((r - 128) * 1.3 + 128), (int)((g - 128) * 1.3 + 128), (int)((b - 128) * 1.3 + 128));
            case DESATURATE -> pack((int)(lum + .5 * (r - lum)), (int)(lum + .5 * (g - lum)), (int)(lum + .5 * (b - lum)));
            case SATURATE -> pack((int)(lum + 1.5 * (r - lum)), (int)(lum + 1.5 * (g - lum)), (int)(lum + 1.5 * (b - lum)));
            default -> rgb;
        };
    }

    private static int[][] morphology(Grid grid,int[][] src,int radius,int slope,boolean max,boolean square,boolean parallel) {
        int[][] result=copy(src);
        FilterComputePool.rows(grid.height(),(long)grid.width()*(2*radius+1)*(2*radius+1),parallel,(from,to)->{
            for(int y=from;y<to;y++)for(int x=0;x<grid.width();x++)
                if(grid.rgb()[y][x]>=0)result[y][x]=morphologyPixel(grid,src,x,y,radius,slope,max,square);
        });
        return result;
    }

    private static int[][] neighborhood(Grid grid,int[][] src,Operation op,int radius,int slope,boolean square,boolean parallel) {
        int[][] result=copy(src);
        RgbNeighborhoodKernel kernel=RgbNeighborhoodKernel.of(radius,square,op==Operation.GAUSSIAN);
        FilterComputePool.rows(grid.height(),(long)grid.width()*kernel.size()*(op==Operation.MEDIAN?2:1),parallel,(from,to)->{
            // Median scratch belongs to this stripe, never to the shared input.
            int[] red=op==Operation.MEDIAN?new int[kernel.size()]:null;
            int[] green=op==Operation.MEDIAN?new int[kernel.size()]:null;
            int[] blue=op==Operation.MEDIAN?new int[kernel.size()]:null;
            for(int y=from;y<to;y++)for(int x=0;x<grid.width();x++)
                if(grid.rgb()[y][x]>=0)result[y][x]=neighborhoodPixel(grid,x,y,slope,op,kernel,red,green,blue);
        });
        return result;
    }

    private static boolean neighborAllowed(Grid grid, int x, int y, int px, int py, int slope) {
        return py >= 0 && px >= 0 && py < grid.height() && px < grid.width()
                && grid.rgb()[py][px] >= 0
                && Math.abs(grid.heights()[py][px] - grid.heights()[y][x]) <= slope;
    }

    private static int[][] pointFilter(int[][] src,Operation op) {
        int[][] out=copy(src);
        for(int y=0;y<src.length;y++)for(int x=0;x<src[y].length;x++)
            if(src[y][x]>=0)out[y][x]=pointPixel(src[y][x],op);
        return out;
    }

    public static int nearest(int color, int[] candidates, int fallbackIndex) {
        if (candidates.length == 0) return fallbackIndex;
        long closest = Long.MAX_VALUE;
        int winner = 0;
        for (int i = 0; i < candidates.length; i++) {
            int c = candidates[i];
            long dr = ((color >> 16) & 255) - ((c >> 16) & 255);
            long dg = ((color >> 8) & 255) - ((c >> 8) & 255);
            long db = (color & 255) - (c & 255);
            long distance = 3 * dr * dr + 6 * dg * dg + 2 * db * db;
            if (distance < closest) { closest = distance; winner = i; }
        }
        return winner;
    }

    public static double luma(int rgb) {
        return 0.2126 * ((rgb >> 16) & 255) + 0.7152 * ((rgb >> 8) & 255) + 0.0722 * (rgb & 255);
    }

    public static int blend(int from, int to, double t) {
        if (from < 0 || to < 0) return from;
        return pack((int)Math.round((from >> 16 & 255) * (1 - t) + (to >> 16 & 255) * t),
                (int)Math.round((from >> 8 & 255) * (1 - t) + (to >> 8 & 255) * t),
                (int)Math.round((from & 255) * (1 - t) + (to & 255) * t));
    }

    public static int pack(int r, int g, int b) {
        return (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }

    public static int[][] copy(int[][] original) {
        int[][] output = new int[original.length][];
        for (int i = 0; i < original.length; i++) output[i] = Arrays.copyOf(original[i], original[i].length);
        return output;
    }
}
