package ru.gravityforest.terrainmorph.core;

import java.util.Locale;

/** CPU stages of a completed paint job, separated from time spent waiting for ticks. */
public record PaintStrokeProfile(long elapsedNanos, long workNanos, int passes,
                                 int stamps, int layers, int changedBlocks,
                                 long captureNanos, long applyNanos, long directNanos,
                                 long batchedCandidates, int batchedSections,
                                 long batchedWrites, long batchedConflicts,
                                 long directChunkWrites, long directChunkFallbacks,
                                 int directSamples, long directSetNanos, long directNotifyNanos,
                                 int vanillaSamples, long vanillaEstimatedNanos,
                                 long skippedCoveredLayers,int asyncSubmitted,int asyncApplied,int asyncStale,int asyncWaitPasses,
                                 long peakPassNanos,long peakLayerNanos) {
    public PaintStrokeProfile(long elapsedNanos,long workNanos,int passes,int stamps,int layers,int changedBlocks,
            long captureNanos,long applyNanos,long directNanos,long batchedCandidates,int batchedSections,
            long batchedWrites,long batchedConflicts,long directChunkWrites,long directChunkFallbacks,
            int directSamples,long directSetNanos,long directNotifyNanos,int vanillaSamples,long vanillaEstimatedNanos,
            long skippedCoveredLayers,int asyncSubmitted,int asyncApplied,int asyncStale,int asyncWaitPasses) {
        this(elapsedNanos,workNanos,passes,stamps,layers,changedBlocks,captureNanos,applyNanos,directNanos,
                batchedCandidates,batchedSections,batchedWrites,batchedConflicts,directChunkWrites,directChunkFallbacks,
                directSamples,directSetNanos,directNotifyNanos,vanillaSamples,vanillaEstimatedNanos,skippedCoveredLayers,
                asyncSubmitted,asyncApplied,asyncStale,asyncWaitPasses,0L,0L);
    }
    /** Previous full constructor for existing callers. */
    public PaintStrokeProfile(long elapsedNanos,long workNanos,int passes,int stamps,int layers,int changedBlocks,
            long captureNanos,long applyNanos,long directNanos,long batchedCandidates,int batchedSections,
            long batchedWrites,long batchedConflicts,long directChunkWrites,long directChunkFallbacks,
            int directSamples,long directSetNanos,long directNotifyNanos,int vanillaSamples,long vanillaEstimatedNanos,long skippedCoveredLayers) {
        this(elapsedNanos,workNanos,passes,stamps,layers,changedBlocks,captureNanos,applyNanos,directNanos,
                batchedCandidates,batchedSections,batchedWrites,batchedConflicts,directChunkWrites,directChunkFallbacks,
                directSamples,directSetNanos,directNotifyNanos,vanillaSamples,vanillaEstimatedNanos,skippedCoveredLayers,0,0,0,0);
    }
    /** Retains compatibility with existing callers and historical tests. */
    public PaintStrokeProfile(long elapsedNanos, long workNanos, int passes,
                              int stamps, int layers, int changedBlocks) {
        this(elapsedNanos, workNanos, passes, stamps, layers, changedBlocks, 0L, 0L, 0L, 0L, 0, 0L, 0L, 0L, 0L, 0, 0L, 0L);
    }

    public PaintStrokeProfile(long elapsedNanos, long workNanos, int passes,
                              int stamps, int layers, int changedBlocks,
                              long captureNanos, long applyNanos, long directNanos) {
        this(elapsedNanos, workNanos, passes, stamps, layers, changedBlocks,
                captureNanos, applyNanos, directNanos, 0L, 0, 0L, 0L, 0L, 0L, 0, 0L, 0L);
    }

    public PaintStrokeProfile(long elapsedNanos, long workNanos, int passes,
                              int stamps, int layers, int changedBlocks,
                              long captureNanos, long applyNanos, long directNanos,
                              long batchedCandidates, int batchedSections) {
        this(elapsedNanos, workNanos, passes, stamps, layers, changedBlocks,
                captureNanos, applyNanos, directNanos,
                batchedCandidates, batchedSections, 0L, 0L, 0L, 0L, 0, 0L, 0L);
    }

    /** Legacy constructor for the per-stroke batch counters. */
    public PaintStrokeProfile(long elapsedNanos, long workNanos, int passes,
                              int stamps, int layers, int changedBlocks,
                              long captureNanos, long applyNanos, long directNanos,
                              long batchedCandidates, int batchedSections,
                              long batchedWrites, long batchedConflicts) {
        this(elapsedNanos,workNanos,passes,stamps,layers,changedBlocks,
                captureNanos,applyNanos,directNanos,batchedCandidates,batchedSections,
                batchedWrites,batchedConflicts,0L,0L,0,0L,0L);
    }

    /** Legacy constructor with batch and direct-write counters. */
    public PaintStrokeProfile(long elapsedNanos, long workNanos, int passes,
                              int stamps, int layers, int changedBlocks,
                              long captureNanos, long applyNanos, long directNanos,
                              long batchedCandidates, int batchedSections,
                              long batchedWrites, long batchedConflicts,
                              long directChunkWrites, long directChunkFallbacks) {
        this(elapsedNanos,workNanos,passes,stamps,layers,changedBlocks,
                captureNanos,applyNanos,directNanos,batchedCandidates,batchedSections,
                batchedWrites,batchedConflicts,directChunkWrites,directChunkFallbacks,
                0,0L,0L);
    }

    /** Backward compatible signature used by earlier direct-write profiling. */
    public PaintStrokeProfile(long elapsedNanos, long workNanos, int passes,
                              int stamps, int layers, int changedBlocks,
                              long captureNanos, long applyNanos, long directNanos,
                              long batchedCandidates, int batchedSections,
                              long batchedWrites, long batchedConflicts,
                              long directChunkWrites, long directChunkFallbacks,
                              int directSamples, long directSetNanos, long directNotifyNanos) {
        this(elapsedNanos,workNanos,passes,stamps,layers,changedBlocks,
                captureNanos,applyNanos,directNanos,batchedCandidates,batchedSections,
                batchedWrites,batchedConflicts,directChunkWrites,directChunkFallbacks,
                directSamples,directSetNanos,directNotifyNanos,0,0L);
    }

    /** Old 20-field constructor retained for source compatibility. */
    public PaintStrokeProfile(long elapsedNanos, long workNanos, int passes,
                              int stamps, int layers, int changedBlocks,
                              long captureNanos, long applyNanos, long directNanos,
                              long batchedCandidates, int batchedSections,
                              long batchedWrites, long batchedConflicts,
                              long directChunkWrites, long directChunkFallbacks,
                              int directSamples, long directSetNanos, long directNotifyNanos,
                              int vanillaSamples, long vanillaEstimatedNanos) {
        this(elapsedNanos,workNanos,passes,stamps,layers,changedBlocks,
                captureNanos,applyNanos,directNanos,batchedCandidates,batchedSections,
                batchedWrites,batchedConflicts,directChunkWrites,directChunkFallbacks,
                directSamples,directSetNanos,directNotifyNanos,
                vanillaSamples,vanillaEstimatedNanos,0L);
    }

    public PaintStrokeProfile {
        if (peakPassNanos < 0 || peakLayerNanos < 0 || elapsedNanos < 0 || workNanos < 0 || passes < 0 || stamps < 0 || layers < 0
                || changedBlocks < 0 || captureNanos < 0 || applyNanos < 0 || directNanos < 0
                || batchedCandidates < 0 || batchedSections < 0
                || batchedWrites < 0 || batchedConflicts < 0
                || directChunkWrites < 0 || directChunkFallbacks < 0
                || directSamples < 0 || directSetNanos < 0 || directNotifyNanos < 0
                || vanillaSamples < 0 || vanillaEstimatedNanos < 0 || skippedCoveredLayers < 0 || asyncSubmitted<0 || asyncApplied<0 || asyncStale<0 || asyncWaitPasses<0)
            throw new IllegalArgumentException("Negative stroke measurements");
    }
    public double vanillaEstimatedMillis() { return vanillaEstimatedNanos / 1_000_000.0; }
    public double sampledSetMillis() { return directSetNanos / 1_000_000.0; }
    public double sampledNotifyMillis() { return directNotifyNanos / 1_000_000.0; }
    public double elapsedMillis() { return elapsedNanos / 1_000_000.0; }
    public double workMillis() { return workNanos / 1_000_000.0; }
    public double otherMillis() { return Math.max(0, elapsedNanos - workNanos) / 1_000_000.0; }
    public double captureMillis() { return captureNanos / 1_000_000.0; }
    public double applyMillis() { return applyNanos / 1_000_000.0; }
    public double directMillis() { return directNanos / 1_000_000.0; }
    public double overheadMillis() {
        return Math.max(0, workNanos - captureNanos - applyNanos - directNanos) / 1_000_000.0;
    }
    public String describe() {
        return String.format(Locale.ROOT,
                "после отпускания %.1f мс, CPU слоёв %.1f мс, ожидание/подготовка/история %.1f мс; "
                        + "чтение поверхности %.1f мс, расчёт и запись %.1f мс, прямая кисть %.1f мс, "
                        + "прочие затраты слоёв %.1f мс; проходов %d, точек %d, слоёв %d, изменений %d; "
                        + "пакетных кандидатов %d, посещений секций %d, "
                        + "успешных пакетных записей %d, конфликтов состояния %d, "
                        + "прямых записей чанка %d, откатов к обычной записи %d; "
                        + "прямая запись (оценка по %d выборкам): запись чанка %.1f мс, уведомления клиента %.1f мс; "
                        + "обычная запись setBlockState (оценка по %d выборкам): %.1f мс; "
                        + "целиком перекрытых слоёв %d; фоновых фильтров %d/%d, пересчётов %d, ожиданий %d"
                        + " | самый долгий проход %.2f мс, слой %.2f мс",
                elapsedMillis(), workMillis(), otherMillis(), captureMillis(), applyMillis(),
                directMillis(), overheadMillis(), passes, stamps, layers, changedBlocks,
                batchedCandidates, batchedSections, batchedWrites, batchedConflicts,
                directChunkWrites, directChunkFallbacks,
                directSamples, sampledSetMillis(), sampledNotifyMillis(),
                vanillaSamples, vanillaEstimatedMillis(), skippedCoveredLayers,asyncApplied,asyncSubmitted,asyncStale,asyncWaitPasses,
                peakPassNanos / 1e6, peakLayerNanos / 1e6);
    }
}
