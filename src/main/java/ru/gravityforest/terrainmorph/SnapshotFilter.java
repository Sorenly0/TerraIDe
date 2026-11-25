package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.DenseFilterRequest;
import ru.gravityforest.terrainmorph.core.FilterComputePool;
import java.util.concurrent.CompletableFuture;

/** One filter policy for synchronous and asynchronous layer evaluation. */
final class SnapshotFilter {
    private static final boolean ASYNC=Boolean.parseBoolean(System.getProperty("terraide.compute.async","true"));
    private static final int MIN_WORK=Math.clamp(Integer.getInteger("terraide.compute.asyncMinWork",32000),8000,200000);
    private static final long HANDOFF_NS=3_000_000L;
    private SnapshotFilter() {}

    private static TonalNeighborhood.Mode tonalOperation(String tool) {
        return switch(tool) {
            case "tonal_median" -> TonalNeighborhood.Mode.MEDIAN;
            case "tonal_erode" -> TonalNeighborhood.Mode.ERODE;
            case "tonal_dilate" -> TonalNeighborhood.Mode.DILATE;
            case "tonal_open" -> TonalNeighborhood.Mode.OPEN;
            case "tonal_close" -> TonalNeighborhood.Mode.CLOSE;
            default -> null;
        };
    }
    private static RgbFilter.Operation rgbOperation(TerrainBrushSettings s) {
        return switch(s.studioTool) {
            case "none" -> s.operation;
            case "gradient","rgb_gaussian" -> RgbFilter.Operation.GAUSSIAN;
            case "rgb_median" -> RgbFilter.Operation.MEDIAN;
            case "rgb_mean" -> RgbFilter.Operation.MEAN;
            case "rgb_contrast" -> RgbFilter.Operation.CONTRAST;
            case "rgb_brighten" -> RgbFilter.Operation.BRIGHTEN;
            case "rgb_darken" -> RgbFilter.Operation.DARKEN;
            default -> null;
        };
    }
    static int[][] compute(TerrainSnapshot snap,TerrainBrushSettings s,boolean preview,
                           boolean reusableScratch,SnapshotScratch scratch) {
        boolean studio=!s.studioTool.equals("none");
        // Allocate/update a sparse-selection mask ONLY for neighborhood filters.
        // Most pointwise tools use the captured RGB directly and do not consume
        // that mask at all; updating it on every overlapping layer was wasted.
        boolean canFilterSparse = !preview && reusableScratch
                && !NatureBrush.isNatureTool(s.studioTool);
        boolean indexedSparse = canFilterSparse && snap.paintOffsets() != null
                && snap.paintCount() > 0 && snap.paintCount() * 4 <= snap.sampledCount();
        boolean[][] sparseFilterTargets = null;
        TonalNeighborhood.Mode tonalMode = tonalOperation(s.studioTool);
        boolean tonalNeighbourhood = tonalMode != null;
        int[][] out;
        if (tonalNeighbourhood) {
            if (canFilterSparse && snap.paintOffsets() == null)
                sparseFilterTargets = scratch.sparseTargets(snap);
            String[][] families = scratch.familyGrid(snap);
            // All layers of the same stroke use a frozen palette and the same
            // identity-stable Block instances. Keep family classifications.

            populateMaterialFamilies(snap,families,scratch);
            TonalNeighborhood.Mode operation = tonalMode;
            if (indexedSparse) {
                out = scratch.sparseOutput(snap);
                if (snap.sampleOffsets() != null)
                    TonalNeighborhood.applySelectedSampleOffsetsInto(snap.samplingGrid(),families,operation,
                            s.kernel,s.maxSlope,s.strength,s.squareKernel,
                            snap.paintOffsets(),snap.paintCount(),
                            snap.sampleOffsets(),snap.sampledCount(),out,scratch.tonalSparseWorkspace);
                else
                    TonalNeighborhood.applySelectedOffsetsInto(snap.samplingGrid(),families,operation,
                            s.kernel,s.maxSlope,s.strength,s.squareKernel,
                            snap.paintOffsets(),snap.paintCount(),out,scratch.tonalSparseWorkspace);
            } else if (sparseFilterTargets == null)
                out = TonalNeighborhood.apply(snap.samplingGrid(), families, operation,
                        s.kernel, s.maxSlope, s.strength, s.squareKernel);
            else {
                out = scratch.sparseOutput(snap);
                TonalNeighborhood.applySelectedInto(snap.samplingGrid(), families, operation,
                        s.kernel, s.maxSlope, s.strength, s.squareKernel, sparseFilterTargets,
                        out, scratch.tonalSparseWorkspace);
            }
        } else if (studio) {
            RgbFilter.Operation rgbTool = rgbOperation(s);
            if (rgbTool != null && canFilterSparse && snap.paintOffsets() == null)
                sparseFilterTargets = scratch.sparseTargets(snap);
            if (rgbTool == null) out = snap.grid().rgb();
            else if (indexedSparse) {
                out = scratch.sparseOutput(snap);
                RgbFilter.applySelectedOffsetsInto(snap.samplingGrid(), rgbTool, s.kernel,
                        s.strength, s.maxSlope, s.squareKernel, snap.paintOffsets(),
                        snap.paintCount(), out, scratch.rgbSparseWorkspace);
            } else if (sparseFilterTargets == null)
                out = RgbFilter.apply(snap.samplingGrid(), rgbTool, s.kernel, s.strength,
                        s.maxSlope, s.squareKernel);
            else {
                out = scratch.sparseOutput(snap);
                RgbFilter.applySelectedInto(snap.samplingGrid(), rgbTool, s.kernel,
                        s.strength, s.maxSlope, s.squareKernel, sparseFilterTargets,
                        out, scratch.rgbSparseWorkspace);
            }
        } else if (indexedSparse) {
            out = scratch.sparseOutput(snap);
            RgbFilter.applySelectedOffsetsInto(snap.samplingGrid(), s.operation, s.kernel,
                    s.strength, s.maxSlope, s.squareKernel, snap.paintOffsets(),
                    snap.paintCount(), out, scratch.rgbSparseWorkspace);
        } else if (!canFilterSparse || (sparseFilterTargets = snap.paintOffsets() == null
                    ? scratch.sparseTargets(snap) : null) == null)
            out = RgbFilter.apply(snap.samplingGrid(), s.operation, s.kernel, s.strength,
                    s.maxSlope, s.squareKernel);
        else {
            out = scratch.sparseOutput(snap);
            RgbFilter.applySelectedInto(snap.samplingGrid(), s.operation, s.kernel,
                    s.strength, s.maxSlope, s.squareKernel, sparseFilterTargets,
                    out, scratch.rgbSparseWorkspace);
        }
        return out;
    }
    record Pending(DenseFilterRequest request,CompletableFuture<int[][]> result) {
        boolean ready(){return result.isDone();}
        void cancel(){result.cancel(false);}
        int[][] validated(TerrainSnapshot fresh,SnapshotScratch scratch) {
            if(!ready())throw new IllegalStateException("Filter is not ready");
            String[][] families=request.needsFamilies()?familyGrid(fresh,scratch):null;
            return request.matches(fresh.samplingGrid(),families)?result.join():null;
        }
    }
    /**
     * Prefer synchronous filtering while time remains. Offload expensive dense
     * layers near the tick boundary; small, sparse and pointwise work would
     * otherwise incur unnecessary tick latency and a second capture.
     */
    static Pending tryStart(TerrainSnapshot snap,TerrainBrushSettings s,SnapshotScratch scratch,long deadline) {
        if(!ASYNC || FilterComputePool.workers()<2 || deadline-System.nanoTime()>HANDOFF_NS
                || snap.paintOffsets()==null || snap.paintCount()<128
                || snap.paintCount()*4<=snap.sampledCount())return null;
        var tonal=tonalOperation(s.studioTool);
        var rgb=rgbOperation(s);
        int kernel=(2*s.kernel+1)*(2*s.kernel+1);
        int cost;
        if(tonal!=null)cost=96+kernel*((tonal==TonalNeighborhood.Mode.OPEN||tonal==TonalNeighborhood.Mode.CLOSE||tonal==TonalNeighborhood.Mode.MEDIAN)?2:1);
        else if(rgb!=null)cost=switch(rgb) {
            case OPEN,CLOSE,MEDIAN -> kernel*2;
            case ERODE,DILATE,MEAN,GAUSSIAN -> kernel;
            default -> 0;
        };
        else return null;
        if((long)snap.sampledCount()*cost<MIN_WORK)return null;
        DenseFilterRequest request=tonal!=null
                ? DenseFilterRequest.tonal(snap.samplingGrid(),familyGrid(snap,scratch),tonal,s.kernel,s.strength,s.maxSlope,s.squareKernel)
                : DenseFilterRequest.rgb(snap.samplingGrid(),rgb,s.kernel,s.strength,s.maxSlope,s.squareKernel);
        var future=FilterComputePool.trySubmit(request::compute);
        return future==null?null:new Pending(request,future);
    }
    private static String[][] familyGrid(TerrainSnapshot snap,SnapshotScratch scratch) {
        String[][] families=scratch.familyGrid(snap);
        populateMaterialFamilies(snap,families,scratch);
        return families;
    }
    private static void populateMaterialFamilies(TerrainSnapshot snap,String[][] families,
                                                  SnapshotScratch scratch) {
        int width=snap.grid().width();
        int[] offsets=snap.sampleOffsets();
        int count=offsets==null ? snap.grid().height()*width : snap.sampledCount();
        for(int i=0;i<count;i++) {
            int offset=offsets==null ? i : offsets[i];
            int row=offset/width,col=offset%width;
            BlockState state=snap.states()[row][col];
            if(state!=null && snap.grid().rgb()[row][col]>=0)
                families[row][col]=scratch.family(state.getBlock());
        }
    }

}
