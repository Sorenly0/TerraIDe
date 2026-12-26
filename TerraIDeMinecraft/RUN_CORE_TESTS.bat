@echo off
setlocal
cd /d "%~dp0"
if not exist ".build-tests" mkdir ".build-tests"
set "SRC=src\main\java\ru\gravityforest\terrainmorph"
javac -encoding UTF-8 -d ".build-tests" "%SRC%\core\NeighborUpdatePolicy.java" "tests\NeighborUpdatePolicyTest.java" "%SRC%\client\EditorPalette.java" "tests\EditorPaletteTest.java" "%SRC%\core\GradientStrokeProgress.java" "%SRC%\core\GradientDither.java" "%SRC%\core\GradientPreviewBands.java" "tests\GradientPreviewBandsTest.java" "%SRC%\client\GradientSwatchGrid.java" "tests\GradientSwatchGridTest.java" "%SRC%\core\GradientImport.java" "tests\GradientImportBehaviorTest.java" "%SRC%\core\GradientWeights.java" "tests\GradientStrokeProgressTest.java" "tests\GradientSpatialBlendTest.java" "%SRC%\core\SourceBlockMask.java" "%SRC%\core\MaskRules.java" "%SRC%\core\PaintMask.java" "%SRC%\core\ToolMaterialPolicy.java" "%SRC%\core\MaterialFamily.java" "%SRC%\core\GradientCategories.java" "%SRC%\core\BrushFootprint.java" "%SRC%\core\BrushWireframe.java" "%SRC%\core\BrushSweptVolume.java" "%SRC%\core\BrushGhostMesh.java" "%SRC%\core\BrushStrokePath.java" "%SRC%\core\BrushFaceGrid.java" "%SRC%\core\BrushVolume.java" "%SRC%\core\BrushLayerStencil.java" "tests\BrushLayerStencilTest.java" "%SRC%\core\HeightRangeMask.java" "%SRC%\core\BiomeBrushArea.java" "%SRC%\core\NatureSettingsProfile.java" "tests\NaturePaintingLookTest.java" "%SRC%\core\OperationTimeline.java" "%SRC%\client\ToolCatalog.java" "%SRC%\client\ToolSliderCatalog.java" "%SRC%\client\EditorOperationFeedback.java" "%SRC%\client\NatureProfileStore.java" "%SRC%\client\EditorLayout.java" "%SRC%\client\EditorPanelSizing.java" "%SRC%\client\EditorSliderLayout.java" "tests\EditorResponsiveLayoutTest.java" "tests\EditorSliderLayoutTest.java" "%SRC%\client\EditorTextFit.java" "tests\EditorTextFitTest.java" "%SRC%\client\EditorViewport.java" "%SRC%\client\EditorViewportRay.java" "%SRC%\client\EditorViewportTransform.java" "%SRC%\client\EditorViewportProjection.java" "%SRC%\client\EditorCameraMotion.java" "%SRC%\client\EditorViewportResolution.java" "%SRC%\client\EditorRenderMetrics.java" "%SRC%\client\EditorResourceMetrics.java" "%SRC%\client\EditorDebugResolution.java" "%SRC%\client\BrushDragSampling.java" "%SRC%\client\MaskPageLayout.java" "%SRC%\client\GradientPanelLayout.java" "tests\GradientPanelLayoutTest.java" "tests\GradientInlineRowLayoutTest.java" "%SRC%\client\MaskModeOptions.java" "tests\MaskModeDropdownTest.java" "tests\BrushDragSamplingTest.java" "tests\ViewportRayConsistencyTest.java" "tests\ViewportTransformTest.java" "tests\ViewportGpuMathTest.java" "tests\ViewportProjectionAgreementTest.java" "tests\RefactorSmokeTest.java" "tests\BrushVolume3DTest.java" "tests\BrushLayerExtentTest.java" "tests\EditorCameraMotionTest.java" "tests\ViewportResolutionScaleTest.java" "tests\EditorResourceMetricsTest.java" "tests\EditorDebugResolutionTest.java" "tests\BrushWireframeTest.java" "tests\BrushSweptVolumeTest.java" "tests\BrushFaceGridTest.java" "tests\SourceBlockMaskTest.java" "tests\HeightRangeMaskTest.java" "tests\BrushSweptSectionsTest.java" "tests\ToolMaterialPolicyTest.java" "%SRC%\client\EditorToolLayout.java" "tests\EditorToolLayoutTest.java" "%SRC%\core\PaintJobProgress.java" "%SRC%\core\PaintStrokeTransfer.java" "tests\PaintStrokeTransferTest.java" "%SRC%\core\WorldPreviewPlan.java" "tests\WorldPreviewPlanFastTest.java" "%SRC%\core\NatureStampSpacing.java" "tests\NatureStampSpacingTest.java" "tests\PaintJobProgressTest.java" "%SRC%\core\BrushStrokeSilhouette.java" "tests\BrushStrokeSilhouetteTest.java" "tests\BrushStrokeSilhouetteLongTest.java" "tests\BrushFaceAllSidesTest.java" "%SRC%\core\SurfaceSamplePolicy.java" "tests\SurfaceSamplePolicyTest.java" "tests\BrushGhostMeshTest.java" "tests\BrushStrokePathTest.java" "tests\MaskPageLayoutTest.java" "%SRC%\client\HsvPanelLayout.java" "tests\HsvPanelLayoutTest.java" "%SRC%\core\HsvColor.java" "tests\RgbChannelIndependenceTest.java"
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\GradientLimit.java" "%SRC%\core\GradientPalette.java" "tests\GradientLimitTest.java"
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\PreparedColorSteps.java" "%SRC%\core\ColorScience.java" "%SRC%\core\GradientHelp.java" "%SRC%\client\GradientCandidateCache.java" "tests\GradientCandidateCacheTest.java" "tests\GradientHelpTopKTest.java" "tests\GradientHelpPinnedTest.java"
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\RgbNeighborhoodKernel.java" "%SRC%\core\FilterComputePool.java" "%SRC%\core\RgbFilter.java" "%SRC%\core\ColorCandidateDistance.java" "%SRC%\core\LoadedChunkNeighbor.java" "tests\RgbFilterOptimizationTest.java" "tests\ColorCandidateDistanceTest.java" "tests\LoadedChunkNeighborTest.java"
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\ColorMatchMemo.java" "tests\ColorMatchMemoTest.java"
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\PreparedGradientDitherTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PreparedGradientDitherTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ColorMatchMemoTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" RgbFilterOptimizationTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ColorCandidateDistanceTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LoadedChunkNeighborTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" WorldPreviewPlanFastTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" GradientCandidateCacheTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" GradientHelpTopKTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" GradientHelpPinnedTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" GradientLimitTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" NeighborUpdatePolicyTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" EditorPaletteTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.client.ViewportRayConsistencyTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ViewportTransformTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ViewportGpuMathTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ViewportProjectionAgreementTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.client.RefactorSmokeTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" BrushLayerStencilTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.core.BrushVolume3DTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.core.BrushLayerExtentTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" EditorCameraMotionTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ViewportResolutionScaleTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" EditorResourceMetricsTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" EditorDebugResolutionTest
java -cp ".build-tests" ru.gravityforest.terrainmorph.core.BrushWireframeTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.core.BrushSweptVolumeTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.core.BrushFaceGridTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" SourceBlockMaskTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" HeightRangeMaskTest
if errorlevel 1 exit /b 1
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.core.BrushSweptSectionsTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ToolMaterialPolicyTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" EditorToolLayoutTest
if errorlevel 1 exit /b 1

java -cp ".build-tests" ru.gravityforest.terrainmorph.core.BrushGhostMeshTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.core.BrushStrokePathTest
if errorlevel 1 exit /b 1

java -cp ".build-tests" SurfaceSamplePolicyTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" BrushStrokeSilhouetteTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" BrushStrokeSilhouetteLongTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" BrushFaceAllSidesTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.client.BrushDragSamplingTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" GradientImportBehaviorTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" GradientPanelLayoutTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" GradientInlineRowLayoutTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" MaskPageLayoutTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" ru.gravityforest.terrainmorph.client.MaskModeDropdownTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PaintJobProgressTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" NaturePaintingLookTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" NatureStampSpacingTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" PaintStrokeTransferTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" GradientStrokeProgressTest
java -cp ".build-tests" GradientSpatialBlendTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" GradientPreviewBandsTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" GradientSwatchGridTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" EditorResponsiveLayoutTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" EditorSliderLayoutTest
if errorlevel 1 exit /b 1
java -cp ".build-tests" EditorTextFitTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" HsvPanelLayoutTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" RgbChannelIndependenceTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\ChunkReadCache.java" "%SRC%\core\LayerMatrixCache.java" "tests\ChunkReadCacheTest.java" "tests\LayerMatrixCacheTest.java" "tests\LayerMatrixTouchedTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ChunkReadCacheTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LayerMatrixCacheTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LayerMatrixTouchedTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\TerrainFeatureMap.java" "%SRC%\core\GeologyProfile.java" "%SRC%\core\NaturePaletteMemo.java" "%SRC%\core\NatureMaterialWeights.java" "%SRC%\core\NatureBrush.java" "%SRC%\core\NatureEnvironment.java" "%SRC%\core\BiomeEnvironmentCache.java" "tests\BiomeEnvironmentCacheTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" BiomeEnvironmentCacheTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\PaintTickBudget.java" "%SRC%\core\StrokeUploadPlan.java" "%SRC%\core\PaintStrokeProfile.java" "tests\PaintTickBudgetTest.java" "tests\StrokeUploadPlanTest.java" "tests\PaintStrokeProfileTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PaintTickBudgetTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" StrokeUploadPlanTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PaintStrokeProfileTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\PalettePatchPreview.java" "tests\PalettePatchPreparedTest.java" "tests\PaintStrokeProfileStagesTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PalettePatchPreparedTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PaintStrokeProfileStagesTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\ChunkSectionBatch.java" "tests\ChunkSectionBatchTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ChunkSectionBatchTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\ChunkSectionBatchIndexTest.java" "tests\ChunkReadCacheCollisionTest.java" "tests\PaintStrokeProfileBatchTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ChunkSectionBatchIndexTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ChunkReadCacheCollisionTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PaintStrokeProfileBatchTest
if errorlevel 1 exit /b 1

javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\DirectChunkWritePolicy.java" "tests\DirectChunkWritePolicyTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" DirectChunkWritePolicyTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\PaintStrokeProfile.java" "tests\PaintStrokeProfileDirectTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PaintStrokeProfileDirectTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\RgbLabMemo.java" "%SRC%\core\TonalNeighborhood.java" "%SRC%\core\LocalSmoothingPalette.java" "tests\TonalNeighborhoodOptimizationTest.java" "tests\LocalSmoothingWorkspaceTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" TonalNeighborhoodOptimizationTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LocalSmoothingWorkspaceTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\IdentityDecisionMemo.java" "%SRC%\core\HistoryBatchCursor.java" "tests\IdentityDecisionMemoTest.java" "tests\HistoryBatchCursorTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" IdentityDecisionMemoTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" HistoryBatchCursorTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\CompactChangeLog.java" "tests\CompactChangeLogTest.java" "tests\CompactHistoryRoundTripTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" CompactChangeLogTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" CompactHistoryRoundTripTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.40: nature observation and primitive-key regression checks.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\RockVoteCounter.java" "%SRC%\core\NatureObservationKeys.java" "tests\RockVoteCounterTest.java" "tests\NatureObservationKeysTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" RockVoteCounterTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" NatureObservationKeysTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.40: client preview height reuse and disconnected ghost cache.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\WorldPreviewHeightCache.java" "tests\WorldPreviewHeightCacheTest.java" "tests\BrushStrokeSilhouetteRunCacheTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" WorldPreviewHeightCacheTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" BrushStrokeSilhouetteRunCacheTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.41: dense active stroke journal matches insertion-order history.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\MutableChangeLog.java" "tests\MutableChangeLogTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" MutableChangeLogTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.42: direct-write eligibility pairs and notification timings.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\DirectWritePairMemo.java" "tests\DirectWritePairMemoTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" DirectWritePairMemoTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\PaintStrokeProfileSyncTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PaintStrokeProfileSyncTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.43 - identical-anchor fast path
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\StrokeAnchorDeduper.java" "tests\StrokeAnchorDeduperTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" StrokeAnchorDeduperTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.44 - nature wall scan regression and vanilla writer profiler.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\NatureWallScan.java" "tests\NatureWallScanTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" NatureWallScanTest
if errorlevel 1 exit /b 1

javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\VanillaWriteSampler.java" "%SRC%\core\PaintStrokeProfile.java" "tests\VanillaWriteSamplerTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" VanillaWriteSamplerTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.45 - reused material ID grid across filtered layers.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\StringGridWorkspace.java" "tests\StringGridWorkspaceTest.java" "tests\StringGridSparseClearTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" StringGridWorkspaceTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" StringGridSparseClearTest
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\PaintStrokeProfile.java" "tests\PaintStrokeProfileOverlapTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PaintStrokeProfileOverlapTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.46 - skip completely repainted layers and fair scheduling.
rem TerraIDE 0.7.51 - sparse dependency halo around new paint destinations.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\LayerPaintCoverage.java" "%SRC%\core\LayerSamplingPolicy.java" "%SRC%\core\LayerSamplingPlan.java" "%SRC%\core\LayerCapturePlan.java" "tests\LayerCapturePlanTest.java" "tests\LayerCaptureBitsetTest.java" "tests\LayerSamplingPlanTest.java" "tests\LayerPaintCoverageTest.java" "tests\PaintTickBudgetFairnessTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LayerPaintCoverageTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LayerSamplingPlanTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LayerCapturePlanTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LayerCaptureBitsetTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PaintTickBudgetFairnessTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.47 - sparse filters with exact dense-filter selected outputs.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\PreparedColorSteps.java" "%SRC%\core\ColorScience.java" "%SRC%\core\RgbNeighborhoodKernel.java" "%SRC%\core\RgbFilter.java" "%SRC%\core\TonalNeighborhood.java" "tests\SparseRgbFilterTest.java" "tests\SparseTonalNeighborhoodTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" SparseRgbFilterTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" SparseTonalNeighborhoodTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.48 - source-mask early out and uniform-material median regression.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\MaterialVoteHistogram.java" "tests\MaterialVoteHistogramTest.java" "tests\SourcePrefilterOptimizationTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" MaterialVoteHistogramTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" SourcePrefilterOptimizationTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.49 - cached sparse output, all RGB and tonal operations.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\SparseOutputReuseTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" SparseOutputReuseTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.53 - spatially compressed exact voxel deduplication.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\SectionVoxelVisitSet.java" "tests\SectionVoxelVisitSetTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" SectionVoxelVisitSetTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.56 - compact target index parity against prior selected filters.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\IndexedSparseFilterTest.java" "tests\TonalSparseSampleOffsetsTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" IndexedSparseFilterTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" TonalSparseSampleOffsetsTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.58 - bounded conversion cache shared by source palettes.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\RgbLabMemo.java" "tests\RgbLabMemoTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" RgbLabMemoTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.59 - layer-local nature reads, memoized geology and section hot path.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\LayerReadCache.java" "%SRC%\core\NaturePaletteMemo.java" "tests\LayerReadCacheTest.java" "tests\NaturePaletteMemoTest.java" "tests\ChunkSectionBatchHotPathTest.java" "tests\NatureChoicePaletteMemoTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LayerReadCacheTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" NaturePaletteMemoTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ChunkSectionBatchHotPathTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" NatureChoicePaletteMemoTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.60 - exact sRGB LUT and upper-median selection parity.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\ColorTransferLutTest.java" "tests\RgbMedianSelectionStressTest.java" "tests\ColorOperationParityTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ColorTransferLutTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" RgbMedianSelectionStressTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ColorOperationParityTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.61 - terminal journal ownership and recyclable visited sections.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\JournalSealOwnershipTest.java" "tests\SectionVoxelReuseTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" JournalSealOwnershipTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" SectionVoxelReuseTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.62 - single-brush strength gate parity.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\BrushStrengthGate.java" "tests\BrushStrengthGateTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" BrushStrengthGateTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.64 - row-wise overlap selection and immutable stencil sharing.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\SingleBrushLayerPlan.java" "tests\SingleBrushLayerPlanTest.java" "tests\BrushStencilSharingTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" SingleBrushLayerPlanTest
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" BrushStencilSharingTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.65 - long stroke intake and upload regression.
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\PendingPaintStroke.java" "tests\LongStrokeIntakeTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" LongStrokeIntakeTest
if errorlevel 1 exit /b 1
rem Coordinate-based chunk windows
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\CoordinateChunkWindow.java" "tests\CoordinateChunkWindowTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" CoordinateChunkWindowTest
if errorlevel 1 exit /b 1
rem Java 25 parallel filter parity
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\ParallelFilterParityTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ParallelFilterParityTest
if errorlevel 1 exit /b 1
rem TerraIDE 0.7.69 quiet editor feedback
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\PaintNoticePolicy.java" "%SRC%\client\ToolCatalog.java" "%SRC%\client\ToolHelp.java" "tests\QuietEditorFeedbackTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ru.gravityforest.terrainmorph.client.QuietEditorFeedbackTest
if errorlevel 1 exit /b 1
rem Block picker scrollbar
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\GridScrollbar.java" "tests\GridScrollbarTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" GridScrollbarTest
if errorlevel 1 exit /b 1
rem Parallel indexed filters
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\ParallelSelectedFilterTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ParallelSelectedFilterTest
if errorlevel 1 exit /b 1
rem Asynchronous filter ownership and validation
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\DenseFilterRequest.java" "tests\AsyncFilterRequestTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" AsyncFilterRequestTest
if errorlevel 1 exit /b 1
rem Coordinate history and indexed catalog
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\BlockSearchIndex.java" "tests\CoordinateHistoryAndCatalogTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" CoordinateHistoryAndCatalogTest
if errorlevel 1 exit /b 1
rem Render raster and radial water parity
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\GradientPreviewRaster.java" "%SRC%\core\RadialWaterSearch.java" "tests\PreviewRasterAndWaterTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PreviewRasterAndWaterTest
if errorlevel 1 exit /b 1
rem Prepared immutable color stepping
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "tests\PreparedColorStepsTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PreparedColorStepsTest
if errorlevel 1 exit /b 1
rem Editor preference persistence
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\client\PreferenceFile.java" "tests\PreferenceFileTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" ru.gravityforest.terrainmorph.client.PreferenceFileTest
if errorlevel 1 exit /b 1
rem Prepared HSV ranking and pixel runs
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\PixelRuns.java" "tests\PreparedHsvAndRunsTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" PreparedHsvAndRunsTest
if errorlevel 1 exit /b 1
rem History replay and ordered request queue
javac -encoding UTF-8 -cp ".build-tests" -d ".build-tests" "%SRC%\core\BoundedHistory.java" "%SRC%\core\HistoryAction.java" "%SRC%\core\HistoryRequestQueue.java" "%SRC%\core\HistoryReplay.java" "tests\HistoryReplayAndQueueTest.java"
if errorlevel 1 exit /b 1
java -ea -cp ".build-tests" HistoryReplayAndQueueTest
if errorlevel 1 exit /b 1
exit /b 0
