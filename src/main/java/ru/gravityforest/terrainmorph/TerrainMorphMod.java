package ru.gravityforest.terrainmorph;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.FallingBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.NeighborUpdatePolicy;
import ru.gravityforest.terrainmorph.core.LocalSmoothingPalette;
import ru.gravityforest.terrainmorph.core.ColorMatchMemo;
import ru.gravityforest.terrainmorph.core.BrushPlane;
import ru.gravityforest.terrainmorph.core.BrushFootprint;
import ru.gravityforest.terrainmorph.core.BrushVolume;
import ru.gravityforest.terrainmorph.core.BrushLayerStencil;
import ru.gravityforest.terrainmorph.core.PaintJobProgress;
import ru.gravityforest.terrainmorph.core.PendingPaintStroke;
import ru.gravityforest.terrainmorph.core.BrushStrokePath;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.MaterialFamily;
import ru.gravityforest.terrainmorph.core.TerrainSamplingGroups;
import ru.gravityforest.terrainmorph.core.TerrainTransitionPolicy;
import ru.gravityforest.terrainmorph.core.BiomeBrushArea;
import ru.gravityforest.terrainmorph.core.TonalSteps;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.Stroke;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.GradientSession;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.GradientCell;
import ru.gravityforest.terrainmorph.core.GradientField;
import ru.gravityforest.terrainmorph.core.GradientStrokeProgress;
import ru.gravityforest.terrainmorph.core.GradientDither;
import ru.gravityforest.terrainmorph.core.GradientBezier;
import ru.gravityforest.terrainmorph.core.GradientPalette;
import ru.gravityforest.terrainmorph.core.GradientWeights;
import ru.gravityforest.terrainmorph.core.GradientCategories;
import ru.gravityforest.terrainmorph.core.PaintMask;
import ru.gravityforest.terrainmorph.core.MaskRules;
import ru.gravityforest.terrainmorph.core.MaskBlockCategories;
import ru.gravityforest.terrainmorph.core.BlendScatter;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.NaturePlacementRules;
import ru.gravityforest.terrainmorph.core.NatureEnvironment;
import ru.gravityforest.terrainmorph.core.TerrainFeatureMap;
import ru.gravityforest.terrainmorph.core.GeologyProfile;
import net.minecraft.particle.ParticleTypes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.Iterator;
import java.util.Collections;
import ru.gravityforest.terrainmorph.core.SectionVoxelVisitSet;

import net.minecraft.registry.tag.FluidTags;

import static ru.gravityforest.terrainmorph.FallingBlockSupport.*;
import static ru.gravityforest.terrainmorph.MaterialCandidateSelector.*;
import static ru.gravityforest.terrainmorph.SurfaceSampler.*;
import static ru.gravityforest.terrainmorph.GradientPaletteCommands.validGradientBlock;
import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;


public final class TerrainMorphMod implements ModInitializer {
    static final int MAX_RADIUS = 16;
    static final int MAX_REACH = 768;
    private static final int MAX_CHANGED_PER_STROKE = 1_000_000;
    private static final int MAX_INTERPOLATED_STAMPS = 24;
    private static final int MAX_INTERPOLATED_VOLUME_STAMPS = 3;
    private static final int MAX_GRADIENT_FIELD = 75_000;
    static void resetGradientSession(ServerCommandSource source) {
        TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
    }
    private static final ColorCatalog CATALOG = new ColorCatalog();
    private static boolean catalogReady;
    private static final Map<UUID, Long> BIOME_FEEDBACK_TIMES = new HashMap<>();
    private static final Map<UUID, PendingPaintStroke<
            PaintStrokePayload.Stamp, net.minecraft.registry.RegistryKey<World>>> INCOMING_STROKES = new HashMap<>();
    private static final Map<UUID, PaintJob> ACTIVE_PAINT_JOBS = new HashMap<>();
    private static final Map<UUID,ru.gravityforest.terrainmorph.core.PaintStrokeProfile> PAINT_PROFILES = new HashMap<>();
    private static long paintTickStartedNs;
    private static final int MAX_LAYERS_PER_TICK = 8192;
    // A single-block painter has a cheap direct path and can process more layers
    // before yielding. Expensive color filters retain the conservative budget.
    private static final int MAX_SINGLE_LAYERS_PER_TICK = 8192;

    /** Reused for all layers of a single frozen color/tonal stroke. */
    private static final class SnapshotScratch {
        final ru.gravityforest.terrainmorph.core.StringGridWorkspace materials =
                new ru.gravityforest.terrainmorph.core.StringGridWorkspace();
        // Tonal smoothing needs BOTH its material-ID grid and the neighborhood
        // family grid at the same time. Never alias the two backing matrices.
        final ru.gravityforest.terrainmorph.core.StringGridWorkspace tonalFamilies =
                new ru.gravityforest.terrainmorph.core.StringGridWorkspace();
        final LocalSmoothingPalette.CandidateWorkspace<MaterialCandidate> smoothing =
                new LocalSmoothingPalette.CandidateWorkspace<>();
        // Lazily allocate only for scheduled color jobs. One-off preview and
        // nature snapshots should not pay for a 2048-entry conversion cache.
        private ru.gravityforest.terrainmorph.core.RgbLabMemo targetLabs;
        ru.gravityforest.terrainmorph.core.RgbLabMemo targetLabs() {
            if (targetLabs == null) targetLabs = new ru.gravityforest.terrainmorph.core.RgbLabMemo();
            return targetLabs;
        }
        // Palette identity is stable for a frozen stroke. Material-median and
        // nature tools sometimes request an exact target block instead of a
        // color match; avoid linear scanning the entire palette per pixel.
        private final java.util.IdentityHashMap<List<MaterialCandidate>,
                java.util.IdentityHashMap<Block,MaterialCandidate>> exactTargets =
                new java.util.IdentityHashMap<>();
        MaterialCandidate exactTarget(List<MaterialCandidate> palette, Block target) {
            java.util.IdentityHashMap<Block,MaterialCandidate> lookup = exactTargets.get(palette);
            if (lookup == null) {
                lookup = new java.util.IdentityHashMap<>();
                for (MaterialCandidate candidate : palette)
                    lookup.putIfAbsent(candidate.block(),candidate);
                exactTargets.put(palette,lookup);
            }
            return lookup.get(target);
        }
        // Reuse the same Lab values that nearestEligible() already needs.
        // Both distances keep the original subtraction/sqrt order and threshold.
        boolean improves(int originalRgb, int targetRgb, MaterialCandidate candidate) {
            ru.gravityforest.terrainmorph.core.RgbLabMemo labs = targetLabs();
            ru.gravityforest.terrainmorph.core.ColorScience.Lab target = labs.get(targetRgb);
            return ColorScience.distance(candidate.lab(),target)
                    < ColorScience.distance(labs.get(originalRgb),target) - 0.008;
        }
        final java.util.IdentityHashMap<Block,String> blockFamilies = new java.util.IdentityHashMap<>();
        // Natural-material lists depend only on a frozen role/source/environment tuple.
        final ru.gravityforest.terrainmorph.core.NaturePaletteMemo naturePalettes =
                new ru.gravityforest.terrainmorph.core.NaturePaletteMemo();
        // One source-policy whitelist per (face-specific candidate list, source block).
        // The list identity keeps different faces and different candidate sets apart.
        private final java.util.IdentityHashMap<List<MaterialCandidate>,
                java.util.IdentityHashMap<Block,List<MaterialCandidate>>> eligibleByPalette =
                new java.util.IdentityHashMap<>();

        List<MaterialCandidate> eligible(List<MaterialCandidate> palette, Block original,
                                         TerrainBrushSettings settings) {
            java.util.IdentityHashMap<Block,List<MaterialCandidate>> bySource = eligibleByPalette.get(palette);
            if (bySource == null) {
                bySource = new java.util.IdentityHashMap<>();
                eligibleByPalette.put(palette,bySource);
            }
            List<MaterialCandidate> filtered = bySource.get(original);
            if (filtered == null) {
                if (bySource.size() > 512) bySource.clear();
                filtered = MaterialCandidateSelector.eligibleCandidates(original,settings,palette);
                bySource.put(original,filtered);
            }
            return filtered;
        }
        // A partially overlapping RGB/tonal layer still samples all neighbors,
        // but its expensive filter only needs to compute NEW paint destinations.
        // Reuse this mask across the whole server-side stroke.
        private boolean[][] sparseTargets;
        private int targetHeight, targetWidth;
        // Stroke-only color output: only cells marked in sparseTargets are
        // ever consumed. Reuse without filling or copying the entire matrix.
        private int[][] sparseFilterOutput;
        final RgbFilter.SelectedWorkspace rgbSparseWorkspace = new RgbFilter.SelectedWorkspace();
        final TonalNeighborhood.SelectedWorkspace tonalSparseWorkspace =
                new TonalNeighborhood.SelectedWorkspace();

        int[][] sparseOutput(TerrainSnapshot snap) {
            int h = snap.grid().height(), w = snap.grid().width();
            if (sparseFilterOutput == null || sparseFilterOutput.length != h
                    || sparseFilterOutput[0].length != w)
                sparseFilterOutput = new int[h][w];
            return sparseFilterOutput;
        }

        boolean[][] sparseTargets(TerrainSnapshot snap) {
            int h = snap.grid().height(), w = snap.grid().width();
            if (h != targetHeight || w != targetWidth) {
                sparseTargets = new boolean[h][w];
                targetHeight = h;
                targetWidth = w;
            }
            int valid = 0, selected = 0;
            BlockPos[][] positions = snap.positions();
            int[][] samples = snap.samplingGrid().rgb();
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                if (samples[y][x] >= 0) valid++;
                boolean required = positions[y][x] != null && samples[y][x] >= 0;
                sparseTargets[y][x] = required;
                if (required) selected++;
            }
            // Two-pass morphological filters need a wider dependency halo.
            // At high coverage their normal dense implementation is cheaper.
            return selected > 0 && selected * 4 <= valid ? sparseTargets : null;
        }

        String[][] grid(TerrainSnapshot snapshot) {
            return snapshot.sampleOffsets() == null
                    ? materials.prepare(snapshot.grid().height(),snapshot.grid().width())
                    : materials.prepareTouched(snapshot.grid().height(),snapshot.grid().width(),
                            snapshot.sampleOffsets(),snapshot.sampledCount());
        }
        String[][] familyGrid(TerrainSnapshot snapshot) {
            return snapshot.sampleOffsets() == null
                    ? tonalFamilies.prepare(snapshot.grid().height(),snapshot.grid().width())
                    : tonalFamilies.prepareTouched(snapshot.grid().height(),snapshot.grid().width(),
                            snapshot.sampleOffsets(),snapshot.sampledCount());
        }
        String family(Block block) {
            return blockFamilies.computeIfAbsent(block,
                    key -> TerrainSamplingGroups.of(BlockIdCache.id(key)));
        }
    }

    private static final class PaintJob {
        final UUID owner;
        final net.minecraft.registry.RegistryKey<World> worldKey;
        final List<PaintStrokePayload.Stamp> stamps;
        final TerrainBrushSettings settings;
        final BrushLayerStencil stencil;
        final SurfaceSampler.LayerWorkspace layerWorkspace = new SurfaceSampler.LayerWorkspace();
        final SnapshotScratch snapshotScratch = new SnapshotScratch();
        final double[] gradientProgressByStamp;
        // Candidate lists vary by visible block face, so memoization is face-local.
        final java.util.EnumMap<Direction,ColorMatchMemo<Block,MaterialCandidate>> selectionMemoByFace =
                new java.util.EnumMap<>(Direction.class);
        final java.util.EnumMap<Direction,Map<String,MaterialCandidate>> candidateLookupByFace =
                new java.util.EnumMap<>(Direction.class);
        final java.util.EnumMap<Direction,Map<String,MaterialCandidateSelector.StepPalette>> stepPaletteByFace =
                new java.util.EnumMap<>(Direction.class);
        final java.util.EnumMap<Direction,List<MaterialCandidate>> candidatesByFace =
                new java.util.EnumMap<>(Direction.class);
        final Stroke stroke;
        final PaintChunkWindow chunkWindow;
        int preparedAnchor = -1;
        final GradientMaterialCache gradientMaterials;
        // Nature brushes never remove the terrain, so re-examining the same voxel
        // in every overlapping stamp is wasted work. A primitive set avoids boxing.
        final SectionVoxelVisitSet sampledNaturePositions;
        // Tracks coordinates already checked by the simple brush. Each voxel
        // is considered once per stroke even when stamps overlap heavily.
        final SectionVoxelVisitSet sampledSinglePositions;
        final ru.gravityforest.terrainmorph.core.SingleBrushLayerPlan singleLayerPlan =
                new ru.gravityforest.terrainmorph.core.SingleBrushLayerPlan();
        final ru.gravityforest.terrainmorph.core.ChunkSectionBatch<BlockState> singleSectionBatch =
                new ru.gravityforest.terrainmorph.core.ChunkSectionBatch<>();
        final BlockPos.Mutable singleCursor = new BlockPos.Mutable();
        final BlockPos.Mutable singleNeighborCursor = new BlockPos.Mutable();
        final BlockPos.Mutable frontCursor = new BlockPos.Mutable();
        final LayerNeighborVisibilityCache singleNeighborVisibility;
        final BlockPos.Mutable batchWriteCursor = new BlockPos.Mutable();
        final LoadedWorldChunkCache singleLayerWorldChunks = new LoadedWorldChunkCache();
        final SourceEligibilityMemo singleBrushEligibility = new SourceEligibilityMemo();
        final ru.gravityforest.terrainmorph.core.IdentityDecisionMemo<Block> singleTargetMemo =
                new ru.gravityforest.terrainmorph.core.IdentityDecisionMemo<>();
        final long queuedAtNanos;
        long workingNanos;
        long captureNanos, applyNanos, directNanos;
        int processingPasses;
        final int totalLayers;
        int index, normal, completedLayers, displayedPercent = -1;
        TerrainProbe probe;
        PaintJob(ServerPlayerEntity player, List<PaintStrokePayload.Stamp> stamps,
                 TerrainBrushSettings settings, List<MaterialCandidate> available, long queuedAtNanos) {
            this.queuedAtNanos=queuedAtNanos;
            // A paint scheduler pass runs synchronously on the server thread.
            // Retain already-loaded chunks across its dozens of neighboring
            // 3D slices, but never beyond the current pass / server tick.
            this.layerWorkspace.retainChunksForPass=true;
            this.owner=player.getUuid();
            this.worldKey=player.getEntityWorld().getRegistryKey();
            this.chunkWindow=new PaintChunkWindow(player.getEntityWorld());
            this.stamps=NatureBrush.isNatureTool(settings.studioTool)
                    ? reduceNatureStamps(stamps,settings.radius)
                    : settings.studioTool.equals("single_brush")
                        ? uniqueSingleBrushAnchors(stamps)
                        : List.copyOf(stamps);
            this.settings=settings;
            this.gradientMaterials=settings.studioTool.equals("gradient_brush")
                    ? new GradientMaterialCache(player.getEntityWorld(),settings) : null;
            this.stencil=BrushLayerStencil.cached(settings.brushShape,settings.radius,settings.brushHeight);
            if(settings.studioTool.equals("gradient_brush") && settings.gradientContinue) {
                List<GradientStrokeProgress.Point> points=new ArrayList<>(this.stamps.size());
                for(PaintStrokePayload.Stamp stamp:this.stamps) {
                    BlockPos pos=stamp.pos();
                    points.add(new GradientStrokeProgress.Point(pos.getX(),pos.getY(),pos.getZ(),
                            stamp.face().ordinal()));
                }
                this.gradientProgressByStamp=GradientStrokeProgress.of(points,settings.radius);
            } else this.gradientProgressByStamp=null;
            this.sampledNaturePositions=NatureBrush.isNatureTool(settings.studioTool)
                    ? new SectionVoxelVisitSet() : null;
            this.sampledSinglePositions=settings.studioTool.equals("single_brush")
                    ? new SectionVoxelVisitSet() : null;
            // Avoid a 4096-slot visibility memo allocation for RGB/nature jobs.
            this.singleNeighborVisibility=this.sampledSinglePositions==null
                    ? null : new LayerNeighborVisibilityCache();
            this.candidatesByFace.put(stamps.get(0).face(),available);
            this.stroke=new Stroke(worldKey, settings.affectOtherBlocks, settings.fastChunkWrites);
            // applySnapshot already skips these positions, but skipping them
            // while CAPTURING removes an entire expensive filter invocation
            // when overlapping stamps have no new paint destinations.
            // Gradient strokes must be exempt: they refine overlapping cells.
            if (!settings.studioTool.equals("gradient_brush")
                    && !settings.studioTool.equals("single_brush")
                    && this.sampledNaturePositions == null)
                this.layerWorkspace.alreadyPainted=this.stroke.changes::containsPacked;
            this.normal=-settings.radius;
            this.totalLayers=PaintJobProgress.totalLayers(this.stamps.size(),settings.radius);
        }
        void advanceAnchor() {
            normal=-settings.radius;
            index++;
            if((index & 15)==0)probe=null;
            if((index & 63)==0 && sampledNaturePositions!=null)sampledNaturePositions.clear();
        }
        void skipAnchor() {
            completedLayers+=2*settings.radius+1;
            advanceAnchor();
        }
        void advanceLayer() {
            completedLayers++;
            if(++normal>settings.radius)advanceAnchor();
        }
    }

    /** Only the ordinary single-block brush is idempotent across identical
     * anchor/face stamps.  Color filters, gradients and nature tools must keep
     * their original stroke ordering and are deliberately NOT compacted. */
    private static List<PaintStrokePayload.Stamp> uniqueSingleBrushAnchors(
            List<PaintStrokePayload.Stamp> stamps) {
        ru.gravityforest.terrainmorph.core.StrokeAnchorDeduper seen =
                new ru.gravityforest.terrainmorph.core.StrokeAnchorDeduper(stamps.size());
        ArrayList<PaintStrokePayload.Stamp> unique = new ArrayList<>(stamps.size());
        for (PaintStrokePayload.Stamp stamp : stamps) {
            if (seen.add(stamp.pos().asLong(), stamp.face().ordinal()))
                unique.add(stamp);
        }
        return List.copyOf(unique);
    }

    private static List<PaintStrokePayload.Stamp> reduceNatureStamps(
            List<PaintStrokePayload.Stamp> stamps,int radius) {
        if(ru.gravityforest.terrainmorph.core.NatureStampSpacing.step(radius)==1)
            return List.copyOf(stamps);
        List<ru.gravityforest.terrainmorph.core.NatureStampSpacing.Point> samples =
                new ArrayList<>(stamps.size());
        for(PaintStrokePayload.Stamp stamp:stamps) {
            BlockPos p=stamp.pos();
            samples.add(new ru.gravityforest.terrainmorph.core.NatureStampSpacing.Point(
                    p.getX(),p.getY(),p.getZ(),stamp.face().ordinal()));
        }
        List<Integer> indices=ru.gravityforest.terrainmorph.core.NatureStampSpacing.keepIndices(samples,radius);
        List<PaintStrokePayload.Stamp> reduced=new ArrayList<>(indices.size());
        for(int i:indices)reduced.add(stamps.get(i));
        return List.copyOf(reduced);
    }

    private static Map<String,MaterialCandidate> materialLookup(List<MaterialCandidate> candidates) {
        Map<String,MaterialCandidate> result=new HashMap<>(Math.max(16,candidates.size()*2));
        for(MaterialCandidate candidate:candidates)result.put(candidate.id(),candidate);
        return result;
    }

    static int paintProfile(ServerCommandSource source) {
        if (!check(source)) return 0;
        UUID id=source.getPlayer().getUuid();
        PaintJob active=ACTIVE_PAINT_JOBS.get(id);
        if(active!=null) {
            info(source,"§8[TerraIDE:profile] §7Мазок в обработке; "+active.completedLayers+" / "+active.totalLayers+" слоёв, "+active.stroke.changes.size()+" блоков; полностью перекрытых слоёв "+active.layerWorkspace.skippedCoveredLayers+".");
            return 1;
        }
        ru.gravityforest.terrainmorph.core.PaintStrokeProfile profile=PAINT_PROFILES.get(id);
        if(profile==null) {
            info(source,"§8[TerraIDE:profile] §7Замеров пока нет. Выполни мазок и повтори /terrainfx paint-profile.");
            return 0;
        }
        info(source,"§8[TerraIDE:profile] §b"+profile.describe());
        return 1;
    }

    private static void sendPaintProgress(ServerPlayerEntity player,int percent,boolean busy,int changed) {
        ServerPlayNetworking.send(player,new PaintProgressPayload(percent,busy,changed));
    }

    private static void receivePaintChunk(MinecraftServer server,ServerPlayerEntity player,PaintStrokePayload payload) {
        UUID id=player.getUuid();
        // An empty non-final packet cancels a pre-uploaded, uncommitted stroke.
        if (!payload.finalChunk() && payload.stamps().isEmpty()) {
            INCOMING_STROKES.remove(id);
            return;
        }
        // Keep invalid transfers invalid through the final packet: never
        // interpret a suffix after a rejected prefix as a new stroke.
        var transfer=INCOMING_STROKES.computeIfAbsent(id,key->
                new PendingPaintStroke<>(player.getEntityWorld().getRegistryKey()));
        if (!player.getCommandSource().hasPermissionLevel(2))
            transfer.invalidate(PendingPaintStroke.Failure.PERMISSION);
        else if (editorBusy(id))
            transfer.invalidate(PendingPaintStroke.Failure.BUSY);
        var world=player.getEntityWorld();
        var eye=player.getEyePos();
        int bottom=world.getBottomY(),top=world.getTopYInclusive();
        transfer.append(world.getRegistryKey(),payload.stamps(),stamp->{
            BlockPos pos=stamp.pos();
            return pos.getY()>=bottom && pos.getY()<=top
                    && PendingPaintStroke.withinReach(
                            pos.getX(),pos.getY(),pos.getZ(),eye.x,eye.y,eye.z,MAX_REACH);
        });
        if(!payload.finalChunk())return;
        long releasePacketAtNanos=System.nanoTime();
        INCOMING_STROKES.remove(id);
        if(transfer.failure()!=null) {
            String reason=switch(transfer.failure()) {
                case WORLD_CHANGED -> "сменилось измерение";
                case LIMIT -> "превышен лимит траектории кисти";
                case BUSY -> "предыдущая операция ещё не завершена";
                case PERMISSION -> "нет прав на редактирование";
            };
            player.sendMessage(Text.literal("§cTerraIDE: мазок отменён — "+reason+"."),false);
            if(!ACTIVE_PAINT_JOBS.containsKey(id))sendPaintProgress(player,100,false,0);
            return;
        }
        List<PaintStrokePayload.Stamp> pending=transfer.accepted();
        if(transfer.rejected()>0)
            player.sendMessage(Text.literal("§eTerraIDE: пропущено точек вне дальности или высоты мира: "
                    +transfer.rejected()+". Остальная траектория сохранена."),false);
        if(pending.isEmpty()) {
            sendPaintProgress(player,100,false,0);
            return;
        }
        ServerCommandSource source=player.getCommandSource();
        TerrainBrushSettings frozen=settings(source).snapshot();
        // Direct painting uses a chosen BlockState, not the texture catalog.
        boolean directSingle=frozen.studioTool.equals("single_brush");
        if(!directSingle && !ensureCatalog(source)) {
            sendPaintProgress(player,100,false,0);
            return;
        }
        List<MaterialCandidate> available=directSingle ? List.of()
                : candidates(CATALOG,player.getEntityWorld(),frozen,pending.get(0).face());
        if(available.isEmpty() && !frozen.studioTool.equals("single_brush")
                && !frozen.studioTool.equals("gradient_brush")) {
            player.sendMessage(Text.literal("§cTerraIDE: палитра материалов пуста."),false);
            sendPaintProgress(player,100,false,0);
            return;
        }
        // Each batched stroke has its own full-length gradient; do not mix its
        // palette position with cells cached by a previous stroke.
        if(frozen.studioTool.equals("gradient_brush"))
            TerrainEditingSessions.clearGradient(id);
        PaintJob job;
        try {
            job=new PaintJob(player,pending,frozen,available,releasePacketAtNanos);
        } catch (RuntimeException exception) {
            player.sendMessage(Text.literal("§cTerraIDE: не удалось подготовить мазок: "
                    +exception.getMessage()),false);
            sendPaintProgress(player,100,false,0);
            return;
        }
        ACTIVE_PAINT_JOBS.put(id,job);
        sendPaintProgress(player,0,true,0);
        // Final packet arrives on the server thread. Use a tiny bounded slice now
        // instead of always waiting for the next server tick to begin painting.
        long now=System.nanoTime();
        long immediate=ru.gravityforest.terrainmorph.core.PaintTickBudget.immediateDeadline(paintTickStartedNs,now);
        if(immediate>now)processPaintJobs(server,immediate);
    }

    /** Available shared tick budget after painting; history never increases tick load
     * beyond the same ceiling used by the brush scheduler. */
    static long remainingTickNanos(long now) {
        if (paintTickStartedNs == 0L) return 0L;
        return Math.max(0L,ru.gravityforest.terrainmorph.core.PaintTickBudget.MAX_TICK_NS
                - Math.max(0L,now-paintTickStartedNs));
    }

    private static boolean editorBusy(UUID playerId) {
        return ACTIVE_PAINT_JOBS.containsKey(playerId) || TerrainEditHistory.isBusy(playerId);
    }

    private static int paintStarvedTicks;

    private static void tickPaintJobs(MinecraftServer server) {
        if(ACTIVE_PAINT_JOBS.isEmpty()) { paintStarvedTicks=0; return; }
        long now=System.nanoTime();
        boolean oneDirect=ACTIVE_PAINT_JOBS.size()==1
                && ACTIVE_PAINT_JOBS.values().iterator().next().sampledSinglePositions!=null;
        long start=paintTickStartedNs==0?now:paintTickStartedNs;
        long deadline=ru.gravityforest.terrainmorph.core.PaintTickBudget.deadline(start,now,oneDirect);
        if(ru.gravityforest.terrainmorph.core.PaintTickBudget.hasBudget(deadline,now)) {
            paintStarvedTicks=0;
            processPaintJobs(server,deadline);
        } else if(ru.gravityforest.terrainmorph.core.PaintTickBudget.needsRescue(++paintStarvedTicks)) {
            paintStarvedTicks=0;
            // At most one indivisible layer (or one skipped anchor), once per
            // eight fully starved ticks. Keep the normal budget unchanged.
            processPaintJobs(server,System.nanoTime()
                    +ru.gravityforest.terrainmorph.core.PaintTickBudget.RESCUE_PAINT_NS,true);
        }
    }

    private static void processPaintJobs(MinecraftServer server,long deadline) {
        processPaintJobs(server,deadline,false);
    }

    private static void processPaintJobs(MinecraftServer server,long deadline,boolean rescue) {
        if(ACTIVE_PAINT_JOBS.isEmpty())return;
        Iterator<Map.Entry<UUID,PaintJob>> jobs=ACTIVE_PAINT_JOBS.entrySet().iterator();
        int jobsRemaining=ACTIVE_PAINT_JOBS.size();
        while(jobs.hasNext()) {
            // Each live job receives a fair portion of the *remaining* CPU
            // budget; freed time passes to later jobs. With one active editor,
            // the original deadline and throughput are unchanged.
            long now=System.nanoTime();
            if(!rescue && now>=deadline)break;
            long fairDeadline=ru.gravityforest.terrainmorph.core.PaintTickBudget.fairJobDeadline(
                    now,deadline,jobsRemaining--);
            PaintJob job=jobs.next().getValue();
            ServerPlayerEntity player=server.getPlayerManager().getPlayer(job.owner);
            if(player==null) { job.chunkWindow.close();jobs.remove();continue; }
            if(!player.getEntityWorld().getRegistryKey().equals(job.worldKey)) {
                // Preserve the partial stroke in history if the player changes dimension.
                finishPaintJob(player,job);
                jobs.remove();continue;
            }
            ServerWorld world=player.getEntityWorld();
            boolean directSingle=job.sampledSinglePositions!=null;
            long jobDeadline=fairDeadline;
            long workStarted=System.nanoTime();
            job.processingPasses++;
            int layerLimit=rescue?1:directSingle?MAX_SINGLE_LAYERS_PER_TICK:MAX_LAYERS_PER_TICK;
            int iterations=0;
            job.chunkWindow.beginPass();
            try {
                do {
                    if(job.index>=job.stamps.size() || job.stroke.capped) break;
                    PaintStrokePayload.Stamp stamp=job.stamps.get(job.index);
                    BlockPos anchor=stamp.pos();
                    Direction face=stamp.face();
                    // Hold only the current coordinate window, independent of camera position.
                    // Missing chunks are requested asynchronously by vanilla tickets.
                    // Never consume a layer while its required terrain is unavailable.
                    if(job.preparedAnchor!=job.index) {
                        if(job.chunkWindow.prepareBrush(anchor,face,job.settings)) job.probe=null;
                        job.preparedAnchor=job.index;
                    }
                    if(!job.chunkWindow.ready()) break;
                    LoadedWorldChunkCache anchorChunks=directSingle
                            ? job.singleLayerWorldChunks : job.layerWorkspace.worldChunks;
                    if(anchor.getY()>=world.getBottomY() && anchor.getY()<=world.getTopYInclusive()
                            && anchorChunks.get(world,anchor.getX()>>4,anchor.getZ()>>4)!=null) {
                        if(job.normal==-job.settings.radius) {
                            BlockPos ahead=job.frontCursor.set(
                                    anchor.getX()+face.getOffsetX(),
                                    anchor.getY()+face.getOffsetY(),
                                    anchor.getZ()+face.getOffsetZ());
                            BlockState base=anchorChunks.read(world,anchor);
                            BlockState front=ahead.getY()<world.getBottomY()
                                    || ahead.getY()>world.getTopYInclusive()
                                    ? null : anchorChunks.read(world,ahead);
                            if(base==null || front==null
                                    || !SurfaceSampler.safeBrushAnchor(world,anchor,base)) {
                                if(base==null || (front==null && ahead.getY()>=world.getBottomY()
                                        && ahead.getY()<=world.getTopYInclusive()))
                                    throw new IllegalStateException("Чанк стал недоступен после загрузки; мазок остановлен.");
                                job.skipAnchor();
                                iterations++;
                                continue;
                            }
                            if (SurfaceSampler.brushSolid(world,ahead,front)) {
                                job.skipAnchor();
                                iterations++;
                                continue;
                            }
                        }
                        BrushLayerStencil.Layer brushLayer=job.stencil.layer(job.normal);
                        // A brand-new stamp has no overlapping slice voxels.
                        // Build sparse dependency halos only for subsequent stamps.
                        job.layerWorkspace.optimizeOverlapSamples = job.index > 0;
                        if(directSingle) {
                            long stageStart = System.nanoTime();
                            try {
                                applySingleBrushLayerFast(world,anchor,face,job.normal,brushLayer,
                                        job.settings,job.stroke,job.sampledSinglePositions,job.singleLayerPlan,
                                        job.singleCursor,job.singleNeighborCursor,job.singleNeighborVisibility,
                                        job.singleSectionBatch,job.batchWriteCursor,job.singleLayerWorldChunks,
                                        job.singleBrushEligibility,job.singleTargetMemo);
                            } finally {
                                job.directNanos += System.nanoTime() - stageStart;
                            }
                        } else {
                            if(job.probe==null && NatureBrush.isNatureTool(job.settings.studioTool))
                                job.probe=new TerrainProbe(world,job.layerWorkspace.worldChunks);
                            long captureStart = System.nanoTime();
                            TerrainSnapshot snapshot;
                            try {
                                snapshot=SurfaceSampler.captureVolumeLayer(
                                        CATALOG,world,anchor,face,job.normal,brushLayer,job.settings,
                                        job.sampledNaturePositions,job.layerWorkspace);
                            } finally {
                                job.captureNanos += System.nanoTime() - captureStart;
                            }
                            if(snapshot!=null) {
                                List<MaterialCandidate> candidates=job.candidatesByFace.computeIfAbsent(face,
                                        f->candidates(CATALOG,world,job.settings,f));
                                ColorMatchMemo<Block,MaterialCandidate> selectionMemo=job.selectionMemoByFace
                                        .computeIfAbsent(face,f->new ColorMatchMemo<>());
                                if(selectionMemo.size()>32768)selectionMemo.clear();
                                Map<String,MaterialCandidate> lookup=job.candidateLookupByFace
                                        .computeIfAbsent(face,f->materialLookup(candidates));
                                Map<String,MaterialCandidateSelector.StepPalette> stepPalettes=
                                        job.stepPaletteByFace.computeIfAbsent(face,f->new HashMap<>());
                                // All 2*radius+1 slices of a stamp share the same progress.
                                // Progress is based on the entire mouse path, not slice centers.
                                job.settings.gradientStrokeProgress=job.gradientProgressByStamp==null
                                        ? Double.NaN : job.gradientProgressByStamp[job.index];
                                long applyStart = System.nanoTime();
                                try {
                                    applySnapshot(world,snapshot,job.settings,candidates,false,job.stroke,null,
                                            job.probe,selectionMemo,lookup,stepPalettes,job.gradientMaterials,
                                            job.snapshotScratch);
                                } finally {
                                    job.applyNanos += System.nanoTime() - applyStart;
                                }
                            }
                        }
                    } else {
                        // A missing chunk must not turn into an apparently completed layer.
                        throw new IllegalStateException("Чанк мазка недоступен после загрузки.");
                    }
                    job.advanceLayer();
                    iterations++;
                } while(iterations<layerLimit && System.nanoTime()<jobDeadline);
            } catch (Exception exception) {
                player.sendMessage(Text.literal("§cTerraIDE: ошибка применения мазка: "+exception.getMessage()),false);
                finishPaintJob(player,job);
                jobs.remove();
                continue;
            } finally {
                job.workingNanos+=Math.max(0,System.nanoTime()-workStarted);
                // Also executes on exceptions/early continue, so WorldChunk
                // references cannot survive into a subsequent server tick.
                job.layerWorkspace.worldChunks.clear();
                job.singleLayerWorldChunks.clear();
                job.stroke.otherToolChunks.clear();
            }
            if(job.index>=job.stamps.size() || job.stroke.capped) {
                finishPaintJob(player,job);
                jobs.remove();
            } else {
                int percent=PaintJobProgress.workingPercent(job.completedLayers,job.totalLayers);
                if(percent!=job.displayedPercent) {
                    sendPaintProgress(player,percent,true,job.stroke.changes.size());
                    job.displayedPercent=percent;
                }
            }
            if(rescue || System.nanoTime()>=jobDeadline)break;
        }
    }

    private static void finishPaintJob(ServerPlayerEntity player,PaintJob job) {
        job.chunkWindow.close();
        ServerCommandSource source=player.getCommandSource();
        int effective=completeStroke(source,job.stroke,job.settings.studioTool);
        if(job.stroke.capped)
            player.sendMessage(Text.literal("§eTerraIDE: достигнут лимит изменений мазка (1 000 000 блоков). Записанная часть сохранена в Undo."),false);
        if(effective==0)
            player.sendMessage(Text.literal("§eTerraIDE: мазок завершён, но блоки не изменены. Проверь маски, материал и загрузку чанков."),false);
        long elapsed=Math.max(0,System.nanoTime()-job.queuedAtNanos);
        PAINT_PROFILES.put(job.owner,new ru.gravityforest.terrainmorph.core.PaintStrokeProfile(
                elapsed,job.workingNanos,job.processingPasses,job.stamps.size(),
                job.completedLayers,job.stroke.changes.size(),
                job.captureNanos,job.applyNanos,job.directNanos,
                job.stroke.batchedCandidates,job.stroke.batchedSections,
                job.stroke.batchedWrites,job.stroke.batchedConflicts,
                job.stroke.directChunkWrites,job.stroke.directChunkFallbacks,
                job.singleLayerWorldChunks.sampledWrites() + job.stroke.otherToolChunks.sampledWrites(),
                job.singleLayerWorldChunks.estimatedChunkWriteNanos()
                        + job.stroke.otherToolChunks.estimatedChunkWriteNanos(),
                job.singleLayerWorldChunks.estimatedNotifyNanos()
                        + job.stroke.otherToolChunks.estimatedNotifyNanos(),
                job.stroke.vanillaWrites.samples(),
                job.stroke.vanillaWrites.estimatedNanos(),
                job.layerWorkspace.skippedCoveredLayers));
        sendPaintProgress(player,100,false,job.stroke.changes.size());
    }




    @Override
    public void onInitialize() {
        PaintChunkWindow.initialize();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for(PaintJob job:ACTIVE_PAINT_JOBS.values())job.chunkWindow.close();
            ACTIVE_PAINT_JOBS.clear();
            INCOMING_STROKES.clear();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                dispatcher.register(TerrainCommandTree.commands()));
        
        PayloadTypeRegistry.playC2S().register(EditorCameraPayload.ID, EditorCameraPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(EditorCameraPayload.ID,
                (payload, context) -> EditorCameraSessions.accept(context.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(EditorCameraSessions::serverTick);
        ServerTickEvents.START_SERVER_TICK.register(server -> paintTickStartedNs=System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(TerrainMorphMod::tickPaintJobs);
        ServerTickEvents.END_SERVER_TICK.register(TerrainEditHistory::serverTick);
        PayloadTypeRegistry.playC2S().register(PaintStrokePayload.ID,PaintStrokePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PaintProgressPayload.ID,PaintProgressPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PaintStrokePayload.ID,
                (payload,context)->context.server().execute(()->receivePaintChunk(context.server(),context.player(),payload)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            EditorCameraSessions.onDisconnect(handler.getPlayer());
            UUID id=handler.getPlayer().getUuid();
            TerrainEditHistory.clearPlayer(id);
            TerrainEditingSessions.clearPlayer(id);
            BIOME_FEEDBACK_TIMES.remove(id);
            INCOMING_STROKES.remove(id);
            PaintJob removed=ACTIVE_PAINT_JOBS.remove(id);
            if(removed!=null)removed.chunkWindow.close();
            PAINT_PROFILES.remove(id);
        });
    }





    static int setFallingFoundation(ServerCommandSource source,String mode) {
        if(!check(source) || !(mode.equals("on")||mode.equals("off")))return 0;
        TerrainBrushSettings s=settings(source);
        if(mode.equals("on"))s.foundationTools.add(s.studioTool);
        else s.foundationTools.remove(s.studioTool);
        return 1;
    }

    static int selectPaintBlock(ServerCommandSource source,String id) {
        if(!check(source))return 0;
        Identifier key=Identifier.tryParse(id);
        if(key==null || !Registries.BLOCK.containsId(key))return 0;
        Block block=Registries.BLOCK.get(key);
        BlockState state=block.getDefaultState();
        if(block==Blocks.AIR || block==Blocks.BEDROCK || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || block.asItem().getDefaultStack().isEmpty()
                || !ru.gravityforest.terrainmorph.core.SurfaceSamplePolicy.brushSurface(
                        state.isFullCube(source.getWorld(),BlockPos.ORIGIN),state.isIn(BlockTags.LEAVES)))return 0;
        settings(source).paintBlock=block;
        return 1;
    }
    static int studio(ServerCommandSource source, String field, String value) {
        if (!check(source)) return 0;
        TerrainBrushSettings s = settings(source);
        switch (field) {
            case "tool" -> {
                if (!List.of("none", "harmony", "gradient", "gradient_brush", "single_brush", "temperature", "tone", "material_median", "tonal_dark", "tonal_light", "tonal_median", "tonal_erode", "tonal_dilate", "tonal_open", "tonal_close", "saturation", "sat_more", "sat_less", "rgb_median", "rgb_mean", "rgb_gaussian", "rgb_contrast", "rgb_brighten", "rgb_darken", "blend_scatter",
                        "nature_cliff", "nature_forest", "nature_moss", "nature_shore", "nature_talus",
                        "nature_strata", "nature_transition", "nature_weather", "nature_grass").contains(value)) return 0;
                s.studioTool = value;
                
            }
            case "harmony" -> {
                if (!List.of("analog", "complement", "triad", "split_complement", "tetrad", "monochrome").contains(value)) return 0;
                s.harmony = value;
            }
            case "temperature" -> {
                if (!List.of("warm", "cool").contains(value)) return 0;
                s.temperature = value;
            }
            case "saturationMode" -> {
                if (!List.of("more", "less").contains(value)) return 0;
                s.saturationMode=value;
            }
            case "temperatureLight" -> {
                if (!List.of("keep", "free").contains(value)) return 0;
                s.temperatureKeepLight=value.equals("keep");
            }
            case "kernelShape" -> {
                if (!List.of("circle", "square").contains(value)) return 0;
                s.squareKernel=value.equals("square");
            }
            case "family" -> {
                if (!value.equals("on") && !value.equals("off")) return 0;
                s.paintMask = value.equals("on") ? PaintMask.SAME : PaintMask.ALL;
            }
            default -> { return 0; }
        }
        
        return 1;
    }


    static int paintMask(ServerCommandSource source, String value) {
        if (!check(source) || !PaintMask.valid(value)) {
            error(source, "Неизвестная маска: " + value);
            return 0;
        }
        TerrainBrushSettings s = settings(source);
        if (!s.paintMask.equals(value)) {
            s.paintMask = value;
            s.sourceMask = PaintMask.SAME.equals(value) ? PaintMask.ALL : value;
            s.targetMask = value;
            TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
        }
        return 1;
    }

    static int setSeparateMask(ServerCommandSource source,boolean sourceMask,String value) {
        if(!check(source)||!PaintMask.valid(value))return 0;
        TerrainBrushSettings settings=settings(source);
        if(sourceMask)settings.sourceMask=value;
        else settings.targetMask=value;
        TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
        return 1;
    }

    
    static int maskGroup(ServerCommandSource source,boolean sourceSide,boolean add,String category) {
        if(!check(source) || !MaskBlockCategories.valid(category) || category.equals("all"))return 0;
        TerrainBrushSettings settings=settings(source);
        Set<String> selected=sourceSide?settings.sourceBlocks:settings.targetBlocks;
        ServerWorld world=source.getWorld();
        List<String> ids=new ArrayList<>();
        for(Block block:Registries.BLOCK) {
            Identifier key=Registries.BLOCK.getId(block);
            String name=key.getPath();
            if(!key.getNamespace().equals("minecraft") || !MaskBlockCategories.matches(category,key.toString())
                    || name.contains("glazed_terracotta") || name.contains("command_block")
                    || name.contains("spawner") || name.contains("structure") || name.contains("portal")
                    || block==Blocks.BEDROCK || block==Blocks.BARRIER || block.getDefaultState().hasBlockEntity()
                    || !block.getDefaultState().getFluidState().isEmpty()
                    || !ru.gravityforest.terrainmorph.core.SurfaceSamplePolicy.brushSurface(
                        block.getDefaultState().isFullCube(world,BlockPos.ORIGIN),
                        block.getDefaultState().isIn(BlockTags.LEAVES))
                    || block.asItem().getDefaultStack().isEmpty())continue;
            ids.add(key.toString());
        }
        ids.sort(String::compareTo);
        int count=0;
        for(String id:ids) {
            if(add) {
                if(!selected.contains(id) && selected.size()<128){selected.add(id);count++;}
            } else if(selected.remove(id))count++;
        }
        if(add) {
            if(sourceSide)settings.sourceMask=PaintMask.CUSTOM;
            else settings.targetMask=PaintMask.CUSTOM;
        }
        TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
        return count;
    }

    static int sourceBlock(ServerCommandSource source, String operation, String id) {
        if (!check(source)) return 0;
        return maskBlock(source,true,operation,id);
    }
    static int maskBlock(ServerCommandSource source, boolean sourceSide, String operation, String id) {
        if (!check(source)) return 0;
        TerrainBrushSettings settings = settings(source);
        Set<String> blocks = sourceSide ? settings.sourceBlocks : settings.targetBlocks;
        if (operation.equals("clear")) {
            blocks.clear();
        } else {
            Identifier parsed = Identifier.tryParse(id);
            if (parsed == null || !"minecraft".equals(parsed.getNamespace())
                    || !Registries.BLOCK.containsId(parsed)) return 0;
            String blockId = parsed.toString();
            if (operation.equals("add")) {
                if (blocks.size() >= 128 && !blocks.contains(blockId)) return 0;
                blocks.add(blockId);
            } else if (operation.equals("remove")) blocks.remove(blockId);
            else return 0;
        }
        TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
        return 1;
    }
    private static boolean sourceAllowed(TerrainBrushSettings s, String blockId) {
        return ru.gravityforest.terrainmorph.core.SourceBlockMask.allows(
                s.sourceMask, s.sourceBlocks, blockId);
    }


















    static int inspect3d(ServerCommandSource source, String action, BlockPos anchor, String faceName) {
        if (!check(source) || !ensureCatalog(source)) return 0;
        Direction face;
        try { face = Direction.valueOf(faceName.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { error(source, "Неверная грань"); return 0; }
        ServerWorld world = source.getWorld();
        if (source.getPlayer().squaredDistanceTo(anchor.getX()+.5, anchor.getY()+.5, anchor.getZ()+.5) > (double) settings(source).reach * settings(source).reach
                || !world.isChunkLoaded(anchor.getX() >> 4, anchor.getZ() >> 4)) return 0;
        TerrainBrushSettings s = settings(source);
        BlockState clicked = world.getBlockState(anchor);
        if (clicked.isAir()) { error(source, "Сначала наведи прицел на блок"); return 0; }
        int sampled = CATALOG.color(clicked.getBlock());
        if (action.equals("sample")) {
            s.anchor = sampled;
            info(source, "§aПипетка: §f" + Registries.BLOCK.getId(clicked.getBlock()) + "  "
                    + ColorScience.hex(sampled) + "  L=" + String.format(Locale.ROOT, "%.2f", ColorScience.toLab(sampled).l()));
            return 1;
        }
        if (!editable(world, anchor, clicked, s)) { error(source, "Блок защищён настройкой 'Исходные'"); return 0; }
        TerrainSnapshot snap = capturePlane(CATALOG,world, anchor, face, Math.max(s.radius,s.brushHeight) + 2*s.kernel + 1, s);
        if (action.equals("analyze")) {
            Map<Block,Integer> counts = new HashMap<>();
            int valid = 0;
            for (int row=0; row<snap.grid().height(); row++) for (int col=0; col<snap.grid().width(); col++) {
                if (!insideBrush(s,col - snap.center(), row - snap.center())) continue;
                BlockState state = snap.states()[row][col];
                if (state == null) continue;
                counts.merge(state.getBlock(), 1, Integer::sum); valid++;
            }
            info(source, "§aАнализ поверхности: §f" + valid + " блоков, " + counts.size() + " материалов");
            counts.entrySet().stream().sorted((a,b)->Integer.compare(b.getValue(),a.getValue()))
                    .limit(5).forEach(e -> info(source, "§7" + Registries.BLOCK.getId(e.getKey())
                            + "  " + e.getValue() + " шт.  " + ColorScience.hex(CATALOG.color(e.getKey()))));
            return valid;
        }
        List<MaterialCandidate> available = candidates(CATALOG,world, s);
        if (available.isEmpty() && !s.studioTool.equals("gradient_brush") && !s.studioTool.equals("single_brush")) { error(source, "Палитра пуста"); return 0; }
        Map<BlockPos,BlockState> proposed = new LinkedHashMap<>();
        int predicted = applySnapshot(world, snap, s, available, true, null, proposed);
        info(source, "§eПредпросмотр: §f" + predicted + " предполагаемых замен; мир не изменён");
        if (predicted == 0) info(source, "§7Если ожидаешь замены: проверь семейство, исходный блок и выходную палитру (safe/natural/custom). У некоторых ванильных блоков нет цветовых аналогов.");
        Map<Block,Integer> afterCounts = new HashMap<>();
        for (BlockState state : proposed.values()) afterCounts.merge(state.getBlock(), 1, Integer::sum);
        afterCounts.entrySet().stream().sorted((a,b)->Integer.compare(b.getValue(), a.getValue()))
                .limit(4).forEach(e -> info(source, "§7→ " + Registries.BLOCK.getId(e.getKey())
                        + "  " + e.getValue() + " блоков"));
        int count = 0;
        for (BlockPos p : proposed.keySet()) {
            if (count++ >= 100) break;
            world.spawnParticles(source.getPlayer(), ParticleTypes.END_ROD, true, true,
                    p.getX()+.5 + face.getOffsetX()*.56, p.getY()+.5+face.getOffsetY()*.56,
                    p.getZ()+.5+face.getOffsetZ()*.56, 1, 0, 0, 0, 0);
        }
        return predicted;
    }

    static int setBrushShape(ServerCommandSource source, String shape) {
        if (!check(source)) return 0;
        if (!BrushFootprint.valid(shape)) {
            error(source,"Форма: circle, oval, square, rectangle, diamond");
            return 0;
        }
        settings(source).brushShape=shape;
        return 1;
    }

    private static boolean insideBrush(TerrainBrushSettings s,int u,int v) {
        return BrushFootprint.contains(s.brushShape,u,v,s.radius,s.brushHeight);
    }

    static TerrainBrushSettings settings(ServerCommandSource source) {
        return TerrainEditingSessions.settings(source.getPlayer().getUuid());
    }

    static boolean check(ServerCommandSource source) {
        if (source.getPlayer() == null) { error(source, "Команды доступны только игроку."); return false; }
        return true;
    }

    private static boolean ensureCatalog(ServerCommandSource source) {
        if (!catalogReady) {
            try { CATALOG.reload(source.getWorld()); catalogReady = true; }
            catch (IOException e) { error(source, "Ошибка индекса цветов: " + e.getMessage()); return false; }
        }
        return true;
    }

    static int help(ServerCommandSource source) {
        info(source, "§aTerraIDE 0.7.66§f: G — редактор; ЛКМ — камера, ПКМ — кисть, WASD — движение.");
        info(source, "§7/terrainfx operation median | erode | dilate | open | close | mean | gaussian | brighten | darken | contrast | saturate | desaturate");
        info(source, "§7/terrainfx radius 6; /terrainfx reach 128; /terrainfx kernel 1; /terrainfx strength 100");
        info(source, "§7/terrainfx palette mode safe|natural|all|custom; /terrainfx palette add minecraft:tuff");
        info(source, "§7/terrainfx studio saturation|tonal_dark|tonal_light|harmony|temperature|gradient");
        info(source, "§7/terrainfx harmony analog|complement|triad|split_complement|tetrad|monochrome; /terrainfx family on");
        info(source, "§7/terrainfx saturation-mode more|less; /terrainfx saturation-steps 1..4");
        info(source, "§7/terrainfx source-mask custom; /terrainfx source-block clear|add|remove minecraft:stone");
        info(source, "§7/terrainfx temperature-light keep|free; /terrainfx kernel-shape circle|square");
        info(source, "§7/terrainfx sample3d, analyze3d, preview3d x y z face; /terrainfx undo; /terrainfx redo; /terrainfx history");
        return 1;
    }

    static int status(ServerCommandSource source) {
        if (!check(source) || !ensureCatalog(source)) return 0;
        TerrainBrushSettings s = settings(source);
        info(source, "§aФильтр: §f" + s.operation.name().toLowerCase(Locale.ROOT)
                + " | соседние блоки=" + (s.affectOtherBlocks ? "обновлять" : "сохранять")
                + " | запись в чанк=" + (s.fastChunkWrites && !s.affectOtherBlocks
                        ? "экспериментальная" : s.fastChunkWrites ? "ожидает отключения обновлений" : "обычная")
                + " | кисть=" + s.radius + " | ядро=" + s.kernel
                + " | дальность=" + s.reach + " | сила=" + s.strength + "% | склон=" + s.maxSlope);
        info(source, "§fИсточник=" + s.source + " | выходная палитра=" + s.mode + " | custom=" + s.custom.size()
                + " | цветов в каталоге=" + CATALOG.entries().size());
        info(source, "§fСтудия=" + s.studioTool + " | гармония=" + s.harmony + " | температура=" + s.temperature
                + " | источник=" + s.sourceMask + " (" + s.sourceBlocks.size() + " бл.) | замена=" + s.targetMask + " | пипетка=" + (s.anchor<0 ? "авто" : ColorScience.hex(s.anchor)));
        return 1;
    }

    static int configure(ServerCommandSource source, String field, int value) {
        if (!check(source)) return 0;
        TerrainBrushSettings s = settings(source);
        switch (field) {
            case "radius" -> s.radius = value;
            case "brushHeight" -> s.brushHeight = value;
            case "reach" -> s.reach = value;
            case "heightMask" -> s.heightMaskEnabled = value == 1;
            case "internalInfluence" -> s.internalBlocksInfluence = value == 1;
            case "affectOtherBlocks" -> s.affectOtherBlocks = value == 1;
            case "fastChunkWrites" -> s.fastChunkWrites = value == 1;
            case "kernel" -> s.kernel = value;
            case "strength" -> s.strength = value;
            case "slope" -> s.maxSlope = value;
            case "depth" -> s.depth = 1;
            case "saturationSteps" -> s.saturationSteps = Math.clamp(value,1,4);
            default -> { return 0; }
        }
        
        return 1;
    }

    static int configureNatureEnvironment(ServerCommandSource source, String mode) {
        if (!check(source)) return 0;
        if (!NatureEnvironment.valid(mode)) {
            error(source, "Неизвестная среда. Доступны: " + String.join(", ", NatureEnvironment.MODES));
            return 0;
        }
        settings(source).natureEnvironment = mode;
        return 1;
    }

    static int configureNatureGrass(ServerCommandSource source,String mode) {
        if(!check(source) || !(mode.equals("natural") || mode.equals("mostly")))return 0;
        settings(source).natureGrassMode=mode;
        return 1;
    }

    static int configureNatureGeology(ServerCommandSource source, String mode) {
        if (!check(source))return 0;
        if(!GeologyProfile.validMode(mode)) {
            error(source,"Неизвестная геология: "+String.join(", ",GeologyProfile.MODES));
            return 0;
        }
        settings(source).natureGeology=mode;
        return 1;
    }

    static int configureNature(ServerCommandSource source, String field, int value) {
        if (!check(source)) return 0;
        TerrainBrushSettings settings = settings(source);
        switch (field) {
            case "angle" -> settings.natureCliffAngle = Math.clamp(value, 0, 90);
            case "moisture" -> settings.natureMoisture = Math.clamp(value, 0, 100);
            case "patch" -> settings.naturePatchSize = Math.clamp(value, 3, 32);
            case "detail" -> settings.natureDetail = Math.clamp(value, 0, 100);
            case "minY" -> settings.natureMinY = Math.min(value, settings.natureMaxY);
            case "maxY" -> settings.natureMaxY = Math.max(value, settings.natureMinY);
            case "seed" -> settings.natureSeed = Math.clamp(value, 0, 9999);
            case "feather" -> settings.natureFeather = Math.clamp(value, 0, 30);
            case "strata" -> settings.natureStrataThickness = Math.clamp(value, 2, 24);
            case "tilt" -> settings.natureStrataTilt = Math.clamp(value, -8, 8);
            default -> { return 0; }
        }
        return 1;
    }

    static int operation(ServerCommandSource source, String name) {
        if (!check(source)) return 0;
        try {
            settings(source).operation = RgbFilter.Operation.parse(name);
            settings(source).studioTool = "none";
            info(source, "§aОперация: §f" + name + "§7. Изменений мира нет.");
            return 1;
        } catch (IllegalArgumentException ignored) {
            error(source, "Неизвестная операция. Список: /terrainfx help"); return 0;
        }
    }

    static int source(ServerCommandSource source, String mode) {
        if (!check(source)) return 0;
        if (!mode.equals("terrain") && !mode.equals("all")) { error(source, "terrain или all"); return 0; }
        settings(source).source = mode;
        info(source, "§aРедактируемые исходные блоки: " + mode + "§7. all может затронуть постройки!");
        return 1;
    }

    static int paletteMode(ServerCommandSource source, String mode) {
        if (!check(source)) return 0;
        if (!List.of("safe", "natural", "all", "custom").contains(mode)) {
            error(source, "safe, natural, all или custom"); return 0;
        }
        settings(source).mode = mode;
        info(source, "§aРежим выходной палитры: " + mode + "§7 (мир пока не изменён)");
        return 1;
    }

    static int paletteAdd(ServerCommandSource source, String idText) {
        if (!check(source)) return 0;
        Identifier id = Identifier.tryParse(idText);
        if (id == null || !Registries.BLOCK.containsId(id)) { error(source, "Нет такого блока: " + idText); return 0; }
        Block block = Registries.BLOCK.get(id);
        if (isUnsafe(block)) { error(source, "Нельзя добавлять воздух, технические или блоки с данными."); return 0; }
        TerrainBrushSettings s = settings(source);
        s.custom.add(block);
        s.mode = "custom";
        info(source, "§aДобавлен " + id + " в пользовательскую палитру. Теперь блоков: " + s.custom.size());
        return 1;
    }

    static int paletteRemove(ServerCommandSource source, String idText) {
        if (!check(source)) return 0;
        Identifier id = Identifier.tryParse(idText);
        if (id == null || !Registries.BLOCK.containsId(id)) { error(source, "Неизвестный блок: " + idText); return 0; }
        boolean removed = settings(source).custom.remove(Registries.BLOCK.get(id));
        info(source, removed ? "§aУдалён: " + idText : "§eЭтого блока нет в пользовательской палитре: " + idText);
        return removed ? 1 : 0;
    }

    static int paletteClear(ServerCommandSource source) {
        if (!check(source)) return 0;
        settings(source).custom.clear();
        info(source, "§aПользовательская палитра очищена. Режим не изменился.");
        return 1;
    }

    static int export(ServerCommandSource source) {
        if (!check(source) || !ensureCatalog(source)) return 0;
        try {
            int count = CATALOG.export();
            info(source, "§aЭкспортировано " + count + " блоков: config/terrainmorph/global_palette_export.csv");
            info(source, "§7Цвета основаны на map-color блоков. Для точного цвета текстур есть внешний экстрактор.");
            return count;
        } catch (IOException ex) { error(source, "Не удалось сохранить CSV: " + ex.getMessage()); return 0; }
    }

    static int reload(ServerCommandSource source) {
        if (!check(source)) return 0;
        try {
            int count = CATALOG.reload(source.getWorld());
            catalogReady = true;
            info(source, "§aПалитра RGB загружена: " + count + " блоков. Переопределения: config/terrainmorph/palette_overrides.csv");
            return count;
        } catch (IOException ex) { error(source, "Ошибка: " + ex.getMessage()); return 0; }
    }










    static int begin(ServerCommandSource source) {
        if (!check(source)) return 0;
        ServerPlayerEntity player = source.getPlayer();
        if(editorBusy(player.getUuid()))return 0;
        TerrainEditingSessions.startStroke(player.getUuid(), new Stroke(source.getWorld().getRegistryKey(), settings(source).affectOtherBlocks));
        if (settings(source).studioTool.equals("gradient_brush") && !settings(source).gradientContinue)
            TerrainEditingSessions.clearGradient(player.getUuid());
        return 1;
    }

    static int end(ServerCommandSource source) {
        if (!check(source)) return 0;
        if(editorBusy(source.getPlayer().getUuid()))return 0;
        Stroke stroke = TerrainEditingSessions.finishStroke(source.getPlayer().getUuid());
        return completeStroke(source,stroke);
    }

    private static int completeStroke(ServerCommandSource source,Stroke stroke) {
        return completeStroke(source,stroke,settings(source).studioTool);
    }
    private static int completeStroke(ServerCommandSource source,Stroke stroke,String toolName) {
        if (stroke == null) return 0;
        // History and its displayed count must represent real, distinct net
        // changes, not the preview volume or positions restored to their start state.
        int effective = TerrainEditHistory.commit(source.getPlayer().getUuid(), stroke.worldKey,
                stroke.changes.snapshotNetChanges(), stroke.affectOtherBlocks);
        if (effective > 0) {
            info(source, "§8[TerraIDE:"+toolName+"] §aКисть: изменено " + effective + " блоков; /terrainfx undo"
                    + (stroke.capped ? " §e(достигнут лимит 1 000 000)" : "")
                    + (effective >= 100_000 ? " §6(крупное действие: отмена выполняется по тикам)" : ""));
        }
        return effective;
    }

    static int stamp(ServerCommandSource source, int x, int z, boolean preview) {
        if (!check(source) || editorBusy(source.getPlayer().getUuid())
                || !ensureCatalog(source)) return 0;
        ServerPlayerEntity player = source.getPlayer();
        double dx = player.getX() - x, dz = player.getZ() - z;
        TerrainBrushSettings s = settings(source);
        if (dx * dx + dz * dz > (double) s.reach * s.reach) {
            error(source, "Слишком далеко: максимальная дальность " + s.reach + " блоков."); return 0;
        }
        List<MaterialCandidate> available = candidates(CATALOG,source.getWorld(), s);
        if (available.isEmpty() && !s.studioTool.equals("gradient_brush") && !s.studioTool.equals("single_brush")) { error(source, "Выходная палитра пуста. /terrainfx palette mode natural"); return 0; }
        Stroke stroke = TerrainEditingSessions.currentStroke(player.getUuid());
        if (!preview && stroke == null) {
            
            stroke = new Stroke(source.getWorld().getRegistryKey(), settings(source).affectOtherBlocks);
            TerrainEditingSessions.startStroke(player.getUuid(), stroke);
        }
        if (stroke != null && !stroke.worldKey.equals(source.getWorld().getRegistryKey())) {
            error(source, "Нельзя продолжать мазок в другом измерении."); return 0;
        }
        int changed = 0;
        int prevX = stroke == null ? x : stroke.lastX;
        int prevZ = stroke == null ? z : stroke.lastZ;
        int steps = 1;
        if (!preview && prevX != Integer.MIN_VALUE) {
            steps = Math.min(MAX_INTERPOLATED_STAMPS, Math.max(1,
                    (int) Math.ceil(Math.hypot(x - prevX, z - prevZ) / Math.max(1, s.radius / 2.0))));
        }
        try {
            for (int i = 1; i <= steps; i++) {
                int cx = prevX == Integer.MIN_VALUE ? x : (int)Math.round(prevX + (x - prevX) * (i / (double)steps));
                int cz = prevZ == Integer.MIN_VALUE ? z : (int)Math.round(prevZ + (z - prevZ) * (i / (double)steps));
                changed += applyAt(source.getWorld(), cx, cz, s, available, preview, stroke);
                if (stroke != null && stroke.capped) break;
            }
        } finally {
            // Also release WorldChunk references when a legacy console command
            // throws. No cached chunks survive into the next server tick.
            if (stroke != null) stroke.otherToolChunks.clear();
        }
        if (stroke != null) {
            stroke.lastX = x; stroke.lastZ = z;
        }
        if (preview) info(source, "§eПросмотр: " + changed + " замен вокруг " + x + ", " + z + " (мир не изменён)");
        return changed;
    }

    
    private static int applyAt(ServerWorld world, int cx, int cz, TerrainBrushSettings s,
                               List<MaterialCandidate> available, boolean preview, Stroke stroke) {
        int halo = s.radius + s.kernel * 2 + 1;
        TerrainSnapshot snap = capture(CATALOG,world, cx, cz, halo, s);
        return applySnapshot(world, snap, s, available, preview, stroke, null);
    }

    






    static int stamp3d(ServerCommandSource source, BlockPos anchor, String faceName) {
        if (!check(source) || editorBusy(source.getPlayer().getUuid())
                || !ensureCatalog(source)) return 0;
        Direction face;
        try {
            face = Direction.valueOf(faceName.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            error(source, "Грань: up/down/north/south/east/west");
            return 0;
        }
        ServerPlayerEntity player = source.getPlayer();
        int reach = settings(source).reach;
        net.minecraft.util.math.Vec3d offset = net.minecraft.util.math.Vec3d.ofCenter(anchor).subtract(player.getEyePos());
        double forwardDepth = offset.dotProduct(player.getRotationVec(1.0f));
        
        
        if (forwardDepth <= 0 || forwardDepth > reach + 1.5 || offset.lengthSquared() > (double)MAX_REACH * MAX_REACH) {
            error(source,"Точка за пределами дальности кисти.");return 0;
        }
        ServerWorld world = source.getWorld();
        if (!world.isChunkLoaded(anchor.getX() >> 4, anchor.getZ() >> 4)) return 0;
        BlockState clicked = world.getBlockState(anchor);
        BlockPos ahead = anchor.offset(face);
        if (ahead.getY() < world.getBottomY() || ahead.getY() > world.getTopYInclusive()
                || !world.isChunkLoaded(ahead.getX() >> 4, ahead.getZ() >> 4)
                || !SurfaceSampler.safeBrushAnchor(world, anchor, clicked)) return 0;
        BlockState front=world.getBlockState(ahead);
        if (SurfaceSampler.brushSolid(world,ahead,front))return 0;
        TerrainBrushSettings s = settings(source);
        List<MaterialCandidate> available = candidates(CATALOG,world, s, face);
        if (available.isEmpty() && !s.studioTool.equals("gradient_brush") && !s.studioTool.equals("single_brush")) { error(source, "Пустая палитра; выбери блоки в G."); return 0; }
        Stroke stroke = TerrainEditingSessions.currentStroke(player.getUuid());
        if (stroke == null) {
            stroke = new Stroke(world.getRegistryKey(), s.affectOtherBlocks);
            TerrainEditingSessions.startStroke(player.getUuid(), stroke);
        }
        if (!stroke.worldKey.equals(world.getRegistryKey())) return 0;
        int steps = 1;
        BlockPos previous = stroke.last3d;
        if (previous != null && face == stroke.lastFace &&
                BrushStrokePath.connect(previous.getX(),previous.getY(),previous.getZ(),
                        anchor.getX(),anchor.getY(),anchor.getZ(),s.radius)) {
            steps = Math.min(MAX_INTERPOLATED_VOLUME_STAMPS, Math.max(1,
                    (int)Math.ceil(Math.sqrt(previous.getSquaredDistance(anchor)) / Math.max(1, s.radius))));
        } else previous = anchor;
        int changed = 0;
        for (int index = 1; index <= steps; index++) {
            double t = index / (double)steps;
            BlockPos p = new BlockPos((int)Math.round(previous.getX() + (anchor.getX() - previous.getX()) * t),
                    (int)Math.round(previous.getY() + (anchor.getY() - previous.getY()) * t),
                    (int)Math.round(previous.getZ() + (anchor.getZ() - previous.getZ()) * t));
            for(int normal=-s.radius;normal<=s.radius;normal++) {
                int halo=SurfaceSampler.volumeLayerExtent(s,normal);
                TerrainSnapshot snapshot=SurfaceSampler.captureVolumeLayer(CATALOG,world,p,face,normal,halo,s);
                if(snapshot!=null)changed+=applySnapshot(world,snapshot,s,available,false,stroke,null);
                if(stroke.capped)break;
            }
            if(stroke.capped)break;
        }
        stroke.last3d = anchor;
        stroke.lastFace = face;
        return changed;
    }

    
    /**
     * Fast server-side application for the plain block brush. Unlike color
     * filters, it does not need an RGB array, neighborhood grids, or a fresh
     * snapshot for each 3D layer. Geometry, masks, support rules and Undo still
     * use the same checks as the original brush implementation.
     */
    private static void applySingleBrushLayerFast(ServerWorld world,BlockPos anchor,Direction face,
            int normal,BrushLayerStencil.Layer layer,TerrainBrushSettings settings,Stroke stroke,
            SectionVoxelVisitSet visited,ru.gravityforest.terrainmorph.core.SingleBrushLayerPlan layerPlan,
            BlockPos.Mutable cursor,BlockPos.Mutable neighborCursor,
            LayerNeighborVisibilityCache neighborVisibility,
            ru.gravityforest.terrainmorph.core.ChunkSectionBatch<BlockState> sectionBatch,
            BlockPos.Mutable batchWriteCursor,LoadedWorldChunkCache directChunks,
            SourceEligibilityMemo eligibility,
            ru.gravityforest.terrainmorph.core.IdentityDecisionMemo<Block> targetMemo) {
        if(layer.halo()<0 || stroke.capped)return;
        // The memo cannot outlive a layer: world writes from previous slices
        // may have changed their neighbours and collision geometry.
        neighborVisibility.reset();
        // Read all states in this layer through the same loaded-chunk cache.
        // The scheduler releases the chunk references at the end of its pass.
        BlockState target=settings.paintBlock.getDefaultState();
        String targetId=BlockIdCache.id(settings.paintBlock);
        // A full non-falling cube always preserves the support of any block
        // above it. The target chunk is already verified loaded, so no
        // secondary support reads are necessary for this common material path.
        boolean stableSolidTarget = !(settings.paintBlock instanceof FallingBlock)
                && !target.hasBlockEntity() && target.getFluidState().isEmpty()
                && target.isFullCube(world,anchor);
        boolean batchCandidate = stableSolidTarget && !stroke.affectOtherBlocks
                && settings.depth == 1
                && !settings.foundationTools.contains(settings.studioTool);
        Direction.Axis axis=face.getAxis();
        int faceStep=face.getOffsetX()+face.getOffsetY()+face.getOffsetZ();
        int ax=anchor.getX(),ay=anchor.getY(),az=anchor.getZ();
        int minY=world.getBottomY(),maxY=world.getTopYInclusive();
        int eligibleMinY = settings.heightMaskEnabled ? Math.max(minY,settings.natureMinY) : minY;
        int eligibleMaxY = settings.heightMaskEnabled ? Math.min(maxY,settings.natureMaxY) : maxY;
        int centerY = ay + (axis == Direction.Axis.Y ? normal * faceStep : 0);
        int verticalSpan = axis == Direction.Axis.Y ? 0 : layer.halo();
        if (centerY + verticalSpan < eligibleMinY || centerY - verticalSpan > eligibleMaxY)
            return;
        int faceAxis = axis == Direction.Axis.X ? 0 : axis == Direction.Axis.Y ? 1 : 2;
        int planned = layerPlan.prepare(layer,visited,ax,ay,az,normal,faceAxis,faceStep,
                eligibleMinY,eligibleMaxY,1_600_000);
        boolean sparse = planned >= 0;
        int[] uv = sparse ? layerPlan.offsets() : layer.packedUv();
        int count = sparse ? planned : uv.length;
        for(int uvIndex=0;uvIndex<count;uvIndex++) {
            int packedUv=uv[uvIndex];
            int u=BrushLayerStencil.u(packedUv),v=BrushLayerStencil.v(packedUv);
            int x=ax,y=ay,z=az;
            switch(axis) {
                case X -> {x+=normal*faceStep;y+=v;z+=u;}
                case Y -> {x+=u;y+=normal*faceStep;z+=v;}
                case Z -> {x+=u;y+=v;z+=normal*faceStep;}
            }
            // Most voxels overlap a previous stamp: reject those before
            // expensive chunk checks and world reads. The visited-set is only
            // populated after validating loaded chunks and height limits.
            if(y<minY || y>maxY)continue;
            if(!sparse && visited.contains(x,y,z))continue;
            long packed=BlockPos.asLong(x,y,z);
            if(!ru.gravityforest.terrainmorph.core.HeightRangeMask.allows(
                    settings.heightMaskEnabled,settings.natureMinY,settings.natureMaxY,y))continue;
            cursor.set(x,y,z);
            BlockState before=directChunks.read(world,cursor);
            if(before==null)continue;
            // Keep a bounded cache. On the rare very long stroke, clearing it
            // costs only extra reads, never missed painting or unbounded RAM.
            if(visited.size()>=1_600_000)visited.clear();
            if(!visited.add(x,y,z))continue;
            // Strength is a deterministic function of position. Test it before
            // costly eligibility, block shapes and neighbour scans; visited
            // semantics remain identical even for rejected positions.
            if(!ru.gravityforest.terrainmorph.core.BrushStrengthGate.allows(x,y,z,settings.strength))continue;
            if(before.isAir() || before.equals(target) || !eligibility.allows(before,settings)) continue;
            // The original editable() predicate checked the height restriction
            // above and evaluated isFullCube once. Retain the result for the
            // later batch-safety check, instead of evaluating voxel shape twice.
            boolean beforeFullCube=before.isFullCube(world,cursor);
            if(!ru.gravityforest.terrainmorph.core.SurfaceSamplePolicy.brushSurface(
                    beforeFullCube,!beforeFullCube && before.isIn(BlockTags.LEAVES)))continue;
            // Match the original exposed-surface restriction, independently of
            // which face the player clicked. Interior blocks never become paint
            // targets merely by being inside the 3D brush.
            boolean exposed=SurfaceExposure.isExposed(world,x,y,z,minY,maxY,neighborCursor,face,directChunks,neighborVisibility);
            if(!exposed)continue;
            // Block material restrictions are fixed for a frozen paint job.
            // Cache both accepted and rejected source materials.
            Boolean targetAllowedFromCache=targetMemo.get(target,before.getBlock());
            if(targetAllowedFromCache==null) {
                targetAllowedFromCache=targetAllowed(settings,BlockIdCache.id(before.getBlock()),targetId);
                targetMemo.put(before.getBlock(),targetAllowedFromCache);
            }
            if(!targetAllowedFromCache)continue;
            // Reordering full-cube material changes within a layer is safe
            // when no neighbor physics, foundations or inward writes are used.
            // Non-cube blocks and other complex states retain strict order.
            boolean stableHere = stableSolidTarget && target.isFullCube(world,cursor);
            boolean safe = batchCandidate && stableHere && beforeFullCube
                    && !before.hasBlockEntity() && before.getFluidState().isEmpty()
                    && !(before.getBlock() instanceof FallingBlock);
            if (safe) {
                sectionBatch.add(x,y,z,packed,before);
            } else {
                boolean pendingBatch = !sectionBatch.isEmpty();
                drainSingleSectionBatch(world,sectionBatch,stroke,target,batchWriteCursor,directChunks);
                // A drained batch changes world states. Do not reuse any cached
                // lateral-exposure decisions across the resulting writes.
                if(pendingBatch) neighborVisibility.reset();
                // The read cursor already carries this position; neither
                // Minecraft's synchronous write nor Undo retains the object.
                BlockPos pos=cursor;
                // The state read above is still current unless a preceding
                // batch was just flushed. Other mods cannot edit concurrently
                // on the server thread between these two statements.
                boolean committed=commitReplacement(world,pos,before,target,settings,stroke,
                        stableHere && !pendingBatch,!pendingBatch);
                if(committed) applyInward(world,face,pos,before,target,settings,stroke);
                // Even a failed placement can briefly write then roll back a
                // support block. Discard visibility observations after EVERY
                // non-batched write attempt, not only successful ones.
                neighborVisibility.reset();
            }
            if(stroke.capped)break;
        }
        drainSingleSectionBatch(world,sectionBatch,stroke,target,batchWriteCursor,directChunks);
        neighborVisibility.reset();
    }

    /**
     * Apply a section-local batch using loaded chunks for source-state reads.
     * This avoids a world-level chunk lookup for each candidate. Changes are
     * still validated against current chunk state immediately before writing;
     * direct chunk writes remain optional and all other writes use Minecraft's
     * normal world writer. Undo records only successful replacements.
     */
    private static void drainSingleSectionBatch(ServerWorld world,
            ru.gravityforest.terrainmorph.core.ChunkSectionBatch<BlockState> batch,
            Stroke stroke,BlockState target,BlockPos.Mutable cursor,
            LoadedWorldChunkCache directChunks) {
        if(batch.isEmpty())return;
        stroke.batchedCandidates += batch.size();
        stroke.batchedSections += batch.sections();
        // Every queued candidate is a full, non-falling, fluid-free cube with
        // no block entity. Such a target does not require a support/foundation
        // scan. Keep the authoritative loaded-chunk state check at flush time:
        // earlier writes in this batch may have changed the source.
        // Keep the cache alive across flushes of this one layer. The caller
        // releases the WorldChunk references in its enclosing finally block.
        batch.drain((packed,before)->{
            if(stroke.capped)return;
            cursor.set(BlockPos.unpackLongX(packed),BlockPos.unpackLongY(packed),BlockPos.unpackLongZ(packed));
            BlockState current = directChunks.read(world,cursor);
            if (current == null || !current.equals(before)) {
                stroke.batchedConflicts++;
                return;
            }
            if (commitPreparedSolidReplacement(world,cursor,before,target,stroke,directChunks))
                stroke.batchedWrites++;
        });
    }

    /** Sample normal world writes without timing every individual block. The
     * Minecraft call remains fully authoritative; no neighbor, light or sync
     * work is skipped. */
    private static boolean writeVanilla(ServerWorld world,BlockPos pos,BlockState after,
                                        int updateFlags,Stroke stroke) {
        if(stroke==null)return world.setBlockState(pos,after,updateFlags);
        boolean sample=stroke.vanillaWrites.shouldSampleWrite();
        long started=sample?System.nanoTime():0L;
        try {
            return world.setBlockState(pos,after,updateFlags);
        } finally {
            if(sample)stroke.vanillaWrites.recordSample(System.nanoTime()-started);
        }
    }

    /** Write an already validated stable full-cube replacement once.
     *  Called ONLY by the section batch after verifying the expected state.
     *  A fresh immutable coordinate is retained in Undo because cursor is reused. */
    private static boolean commitPreparedSolidReplacement(ServerWorld world,BlockPos.Mutable cursor,
            BlockState before,BlockState after,Stroke stroke,
            LoadedWorldChunkCache directChunks) {
        if (stroke.changes.size()>=MAX_CHANGED_PER_STROKE && !stroke.changes.containsKey(cursor)) {
            stroke.capped=true;
            return false;
        }
        boolean applied = false;
        boolean directAttempted = false;
        if (stroke.fastChunkWrites && stroke.directPairs.allows(before,after,stroke.directCompatibility)) {
            directAttempted = true;
            // The enclosing batch drain checked the live state above, so this
            // entry point does not repeat the same chunk read.
            applied = DirectChunkWriter.writeVerifiedCompatiblePair(world,cursor,before,after,directChunks);
            if (applied) stroke.directChunkWrites++;
            else stroke.directChunkFallbacks++;
        }
        if (!applied) {
            // The default writer uses the state verified by the batch drain;
            // no world write has occurred in between. If direct writing was
            // attempted, re-read to handle a partially successful mutation.
            BlockState actual=directAttempted ? world.getBlockState(cursor) : before;
            if (actual.equals(after)) applied=true;
            else if (actual.equals(before))
                applied=writeVanilla(world,cursor,after,NeighborUpdatePolicy.flags(false),stroke);
        }
        if(!applied)return false;
        stroke.changes.record(cursor, before, after);
        return true;
    }

    private static int applySingleBrush(ServerWorld world,TerrainSnapshot snap,TerrainBrushSettings s,boolean preview,
                                         Stroke stroke,Map<BlockPos,BlockState> proposed) {
        int changed=0;
        BlockState target=s.paintBlock.getDefaultState();
        String targetId=BlockIdCache.id(s.paintBlock);
        int width = snap.grid().width();
        int[] offsets = snap.paintOffsets();
        int end = offsets == null ? snap.grid().height() * width : snap.paintCount();
        for(int i = 0; i < end; i++) {
            int offset = offsets == null ? i : offsets[i];
            int row = offset / width, col = offset % width;
            if (!insideBrush(s,col-snap.center(),row-snap.center())) continue;
            BlockPos pos=snap.positions()[row][col];
            BlockState before=snap.states()[row][col];
            if(pos==null || before==null || before.equals(target) || !editable(world,pos,before,s))continue;
            String originalId=BlockIdCache.id(before.getBlock());
            if(!targetAllowed(s,originalId,targetId) || !stableReplacement(world,pos,target,s))continue;
            if(!ru.gravityforest.terrainmorph.core.BrushStrengthGate.allows(
                    pos.getX(),pos.getY(),pos.getZ(),s.strength))continue;
            if(preview) {if(proposed!=null){proposed.put(pos,target);previewFoundation(world,pos,target,s,proposed);}changed++;continue;}
            if(!commitReplacement(world,pos,before,target,s,stroke,true)){
                if(stroke!=null && stroke.capped)return changed;
                continue;
            }
            applyInward(world,snap.face(),pos,before,target,s,stroke);
            changed++;
        }
        return changed;
    }

    

    /** Traverse sampled positions rather than a full mostly-empty square for sparse layers. */
    private static void populateMaterialIds(TerrainSnapshot snap, String[][] ids) {
        int width=snap.grid().width();
        int[] offsets=snap.sampleOffsets();
        int count=offsets==null ? snap.grid().height()*width : snap.sampledCount();
        for(int i=0;i<count;i++) {
            int offset=offsets==null ? i : offsets[i];
            int row=offset/width,col=offset%width;
            BlockState state=snap.states()[row][col];
            if(state!=null && snap.grid().rgb()[row][col]>=0)
                ids[row][col]=BlockIdCache.id(state.getBlock());
        }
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

    private static int applySnapshot(ServerWorld world, TerrainSnapshot snap, TerrainBrushSettings s,
                                     List<MaterialCandidate> available, boolean preview, Stroke stroke,
                                     Map<BlockPos,BlockState> proposed) {
        return applySnapshot(world,snap,s,available,preview,stroke,proposed,null);
    }

    private static int applySnapshot(ServerWorld world, TerrainSnapshot snap, TerrainBrushSettings s,
                                     List<MaterialCandidate> available, boolean preview, Stroke stroke,
                                     Map<BlockPos,BlockState> proposed,TerrainProbe sharedProbe) {
        return applySnapshot(world,snap,s,available,preview,stroke,proposed,sharedProbe,null,null,null,null,null);
    }

    private static int applySnapshot(ServerWorld world, TerrainSnapshot snap, TerrainBrushSettings s,
                                     List<MaterialCandidate> available, boolean preview, Stroke stroke,
                                     Map<BlockPos,BlockState> proposed,TerrainProbe sharedProbe,
                                     ColorMatchMemo<Block,MaterialCandidate> sharedSelectionMemo,
                                     Map<String,MaterialCandidate> sharedCandidateLookup,
                                     Map<String,MaterialCandidateSelector.StepPalette> sharedStepPalettes,
                                     GradientMaterialCache sharedGradientMaterials,
                                     SnapshotScratch sharedScratch) {
        if (s.studioTool.equals("single_brush"))
            return applySingleBrush(world,snap,s,preview,stroke,proposed);
        if (s.studioTool.equals("gradient_brush"))
            return applyGradientSnapshot(world, snap, s, preview, stroke, proposed,sharedGradientMaterials);
        SnapshotScratch scratch = sharedScratch != null ? sharedScratch : new SnapshotScratch();
        boolean studio = !s.studioTool.equals("none");
        
        
        
        
        boolean explicitDestination = s.mode.equals("custom") || PaintMask.CUSTOM.equals(s.targetMask);
        boolean localSmoothing = LocalSmoothingPalette.useLocalOnly(s.studioTool,s.operation,
                explicitDestination);
        Map<String,MaterialCandidate> smoothingCatalog = null;
        String[][] smoothingIds = null;
        LocalSmoothingPalette.CandidateWorkspace<MaterialCandidate> smoothingWorkspace =
                localSmoothing ? scratch.smoothing : null;
        if(localSmoothing) {
            smoothingCatalog=sharedCandidateLookup!=null?sharedCandidateLookup:materialLookup(available);
            smoothingIds = scratch.grid(snap);
            populateMaterialIds(snap,smoothingIds);
        }
        // Allocate/update a sparse-selection mask ONLY for neighborhood filters.
        // Most pointwise tools use the captured RGB directly and do not consume
        // that mask at all; updating it on every overlapping layer was wasted.
        boolean canFilterSparse = !preview && sharedScratch != null
                && !NatureBrush.isNatureTool(s.studioTool);
        boolean indexedSparse = canFilterSparse && snap.paintOffsets() != null
                && snap.paintCount() > 0 && snap.paintCount() * 4 <= snap.sampledCount();
        boolean[][] sparseFilterTargets = null;
        boolean tonalNeighbourhood = switch (s.studioTool) {
            case "tonal_median", "tonal_erode", "tonal_dilate", "tonal_open", "tonal_close" -> true;
            default -> false;
        };
        int[][] out;
        if (tonalNeighbourhood) {
            if (canFilterSparse && snap.paintOffsets() == null)
                sparseFilterTargets = scratch.sparseTargets(snap);
            String[][] families = scratch.familyGrid(snap);
            // All layers of the same stroke use a frozen palette and the same
            // identity-stable Block instances. Keep family classifications.

            populateMaterialFamilies(snap,families,scratch);
            TonalNeighborhood.Mode operation = switch (s.studioTool) {
                case "tonal_erode" -> TonalNeighborhood.Mode.ERODE;
                case "tonal_dilate" -> TonalNeighborhood.Mode.DILATE;
                case "tonal_open" -> TonalNeighborhood.Mode.OPEN;
                case "tonal_close" -> TonalNeighborhood.Mode.CLOSE;
                default -> TonalNeighborhood.Mode.MEDIAN;
            };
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
            RgbFilter.Operation rgbTool = switch (s.studioTool) {
                case "gradient", "rgb_gaussian" -> RgbFilter.Operation.GAUSSIAN;
                case "rgb_median" -> RgbFilter.Operation.MEDIAN;
                case "rgb_mean" -> RgbFilter.Operation.MEAN;
                case "rgb_contrast" -> RgbFilter.Operation.CONTRAST;
                case "rgb_brighten" -> RgbFilter.Operation.BRIGHTEN;
                case "rgb_darken" -> RgbFilter.Operation.DARKEN;
                default -> null;
            };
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
        ColorMatchMemo<Block,MaterialCandidate> memo = sharedSelectionMemo != null
                ? sharedSelectionMemo : new ColorMatchMemo<>();
        Map<String,MaterialCandidateSelector.StepPalette> steppingPalettes=
                sharedStepPalettes!=null?sharedStepPalettes:new HashMap<>();
        
        
        String[][] blendIds = null;
        int[][] blendDepths = snap.grid().heights();
        Map<String,MaterialCandidate> blendCandidates = null;
        if (s.studioTool.equals("blend_scatter")) {
            blendIds = scratch.grid(snap);
            populateMaterialIds(snap,blendIds);
            blendCandidates=sharedCandidateLookup!=null?sharedCandidateLookup:materialLookup(available);
        }
        Map<String, MaterialCandidate> natureCandidates = null;
        NatureBrush.Options natureOptions = null;
        TerrainProbe.Observation[][] terrainObservations = null;
        TerrainProbe probe = sharedProbe;
        if (NatureBrush.isNatureTool(s.studioTool)) {
            natureCandidates=sharedCandidateLookup!=null?sharedCandidateLookup:materialLookup(available);
            if (probe == null) probe = new TerrainProbe(world);
            natureOptions = probe.options(s);
            terrainObservations = probe.observationGrid(snap.grid().height(),snap.grid().width(),
                    snap.paintOffsets(),snap.paintCount());
            int natureWidth = snap.grid().width();
            int[] natureOffsets = snap.paintOffsets();
            int natureEnd = natureOffsets == null ? snap.grid().height() * natureWidth : snap.paintCount();
            for(int i=0;i<natureEnd;i++) {
                int offset = natureOffsets == null ? i : natureOffsets[i];
                int row = offset / natureWidth, col = offset % natureWidth;
                if(!insideBrush(s,col-snap.center(),row-snap.center())
                        || snap.states()[row][col]==null || snap.grid().rgb()[row][col]<0) continue;
                BlockPos pos=snap.positions()[row][col];
                if(pos==null || !ColorCatalog.isNatural(snap.states()[row][col].getBlock())
                        || (!preview && stroke!=null && stroke.changes.containsKey(pos))) continue;
                terrainObservations[row][col]=probe.observe(pos,snap.face());
            }
        }
        int count = 0;
        // Modern 3D layers hand us exactly the eligible destinations. Filters
        // still see the full sampled neighborhood; only the final paint loop
        // skips invalid and already-covered grid cells. Legacy snapshots keep
        // the original dense traversal. Offsets are row-major in both paths.
        int paintWidth = snap.grid().width();
        int[] paintOffsets = snap.paintOffsets();
        int paintLimit = paintOffsets != null ? snap.paintCount()
                : snap.grid().height() * paintWidth;
        for (int paintIndex = 0; paintIndex < paintLimit; paintIndex++) {
            int offset = paintOffsets != null ? paintOffsets[paintIndex] : paintIndex;
            int row = offset / paintWidth, col = offset % paintWidth;
            int dX = col - snap.center(), dZ = row - snap.center();
            if (!insideBrush(s,dX,dZ)) continue;
            int originalColor = snap.grid().rgb()[row][col];
            if (originalColor < 0) continue;
            BlockPos pos = snap.positions()[row][col];
            BlockState before = snap.states()[row][col];
            if (pos == null || before == null) continue;
            
            
            if (!preview && stroke != null && stroke.changes.containsKey(pos)) continue;
            Block desiredBlock = null;
            int target = out[row][col];
            if (studio) {
                int anchor = s.anchor < 0 ? snap.grid().rgb()[snap.center()][snap.center()] : s.anchor;
                if (anchor < 0) anchor = originalColor;
                switch (s.studioTool) {
                    case "harmony" -> target = s.strength <= 0 ? originalColor
                            : sharedScratch == null
                            ? ColorScience.harmonize(originalColor,anchor,s.harmony,s.strength)
                            : ColorScience.harmonize(scratch.targetLabs().get(originalColor),
                                    scratch.targetLabs().get(anchor),s.harmony,s.strength);
                    case "temperature" -> target = sharedScratch == null
                            ? ColorScience.temperature(originalColor,s.temperature.equals("warm"),s.strength)
                            : ColorScience.temperature(scratch.targetLabs().get(originalColor),
                                    s.temperature.equals("warm"),s.strength);
                    case "tone" -> target = sharedScratch == null
                            ? ColorScience.balance(originalColor,anchor,s.strength)
                            : ColorScience.balance(scratch.targetLabs().get(originalColor),
                                    scratch.targetLabs().get(anchor),s.strength);
                    case "material_median" -> desiredBlock = materialMedian(snap, row, col, s.kernel, s.maxSlope, s.squareKernel);
                    case "nature_cliff", "nature_forest", "nature_moss", "nature_shore", "nature_talus",
                            "nature_strata", "nature_transition", "nature_weather", "nature_grass" -> {
                        
                        
                        if (!ColorCatalog.isNatural(before.getBlock())
                                || !NatureBrush.allowsHeight(pos.getY(), natureOptions)) continue;
                        TerrainProbe.Observation observation=terrainObservations[row][col];
                        if(observation==null)continue;
                        
                        
                        String environment = probe.environment(pos, s.natureEnvironment);
                        String sourceId = BlockIdCache.id(before.getBlock());
                        NatureBrush.Choice choice = NatureBrush.choose(s.studioTool,
                                observation.surface(),observation.context(),natureOptions,environment,
                                sourceId,observation.nearbyRockId(),s.natureGeology,scratch.naturePalettes);
                        if (!choice.active()) continue;
                        
                        List<String> materials = scratch.naturePalettes.compatible(choice.role(),environment,
                                sourceId,observation.nearbyRockId(),s.natureGeology);
                        for (int materialOffset = 0; materialOffset < materials.size(); materialOffset++) {
                            String candidateId = materials.get((choice.paletteIndex() + materialOffset) % materials.size());
                            
                            
                            if (!GeologyProfile.allowedNatureCandidate(candidateId,sourceId,
                                    environment,s.natureGeology)) continue;
                            
                            
                            if (!TerrainTransitionPolicy.allowsNatureClay(sourceId,candidateId,
                                    observation.surface().waterProximity(),
                                    observation.surface().slopeDegrees())) continue;
                            
                            
                            if (NaturePlacementRules.topOnly(candidateId)
                                    && !NaturePlacementRules.allows(candidateId,
                                            observation.surface().slopeDegrees(),
                                            natureTopExposed(world,pos))) continue;
                            MaterialCandidate candidate = natureCandidates.get(candidateId);
                            if (candidate != null && !stableReplacement(world,pos,candidate.block().getDefaultState(),s)) continue;
                            if (candidate != null && targetAllowed(s, sourceId, candidateId)) {
                                desiredBlock = candidate.block();
                                break;
                            }
                        }
                        if (desiredBlock == null) continue;
                    }
                    case "blend_scatter" -> {
                        String originalId=BlockIdCache.id(before.getBlock());
                        Map<String,MaterialCandidate> catalog=blendCandidates;
                        String targetId=BlendScatter.choose(blendIds,blendDepths,row,col,
                                2*s.kernel+1,s.maxSlope,s.strength,
                                pos.getX(),pos.getY(),pos.getZ(),
                                id -> targetAllowed(s,originalId,id)
                                        && catalog.containsKey(id));
                        if (targetId == null) continue;
                        desiredBlock = catalog.get(targetId).block();
                    }
                    case "tonal_dark", "tonal_light", "saturation", "sat_more", "sat_less" -> {  }
                    case "tonal_median", "tonal_erode", "tonal_dilate", "tonal_open", "tonal_close", "gradient", "rgb_median", "rgb_mean", "rgb_gaussian", "rgb_contrast", "rgb_brighten", "rgb_darken" -> {
                        
                    }
                    default -> { continue; }
                }
            }
            MaterialCandidate chosen;
            boolean tonalStepping = s.studioTool.equals("tonal_dark") || s.studioTool.equals("tonal_light");
            boolean chromaStepping = s.studioTool.equals("saturation") || s.studioTool.equals("sat_more") || s.studioTool.equals("sat_less");
            boolean temperatureStepping = s.studioTool.equals("temperature");
            boolean stepping = tonalStepping || chromaStepping || temperatureStepping;
            if (stepping) {
                boolean more = s.studioTool.equals("sat_more") || (s.studioTool.equals("saturation") && s.saturationMode.equals("more"));
                chosen = chromaStepping
                        ? chromaStep(before.getBlock(), originalColor, available, more, s, s.saturationSteps,steppingPalettes)
                        : temperatureStepping
                        ? temperatureStep(before.getBlock(),originalColor,available,s.temperature.equals("warm"),
                                s,s.strength,s.temperatureKeepLight,steppingPalettes)
                        : tonalStep(before.getBlock(), originalColor, available, s.studioTool.equals("tonal_dark"),s,steppingPalettes);
                
                
                
            } else if (desiredBlock != null) {
                // The indexed lookup preserves the first candidate for a given
                // block, exactly matching the previous palette-order scan.
                MaterialCandidate direct = scratch.exactTarget(available,desiredBlock);
                chosen = direct != null && targetAllowed(s,BlockIdCache.id(before.getBlock()),
                        direct.id()) ? direct : null;
            } else {
                // Reuse the target-color search per source block without string keys.
                Block sourceBlock = before.getBlock();
                boolean cached = !localSmoothing && memo.contains(sourceBlock,target);
                chosen = cached ? memo.get(sourceBlock,target) : null;
                if (!cached) {
                    if(localSmoothing) {
                        List<MaterialCandidate> localCandidates=smoothingWorkspace.candidates(
                                snap.grid(),smoothingIds,row,col,s.kernel,s.maxSlope,s.squareKernel,
                                smoothingCatalog);
                        chosen=nearestCandidate(target,before.getBlock(),s,localCandidates,true);
                    } else chosen = MaterialCandidateSelector.nearestEligible(target,before.getBlock(),
                            scratch.eligible(available,before.getBlock(),s),
                            sharedScratch == null ? null : scratch.targetLabs());
                    
                    
                    
                    if(!localSmoothing)memo.put(sourceBlock,target,chosen);
                }
            }
            if (chosen == null || chosen.block().equals(before.getBlock())) continue;
            
            
            
            if (!NatureBrush.isNatureTool(s.studioTool)
                    && !TerrainTransitionPolicy.allowsAutomaticClay(
                            BlockIdCache.id(before.getBlock()),
                            BlockIdCache.id(chosen.block()),
                            explicitDestination)) continue;
            
            
            if (!stepping && desiredBlock == null
                    && !(sharedScratch != null ? scratch.improves(originalColor,target,chosen)
                    : ColorScience.distance(chosen.rgb(),target)
                            < ColorScience.distance(originalColor,target) - 0.008)) continue;
            BlockState after = chosen.block().getDefaultState();
            if (NatureBrush.isNatureTool(s.studioTool)
                    && NaturePlacementRules.topOnly(BlockIdCache.id(after.getBlock()))
                    && !NaturePlacementRules.allows(
                            BlockIdCache.id(after.getBlock()),
                            terrainObservations[row][col].surface().slopeDegrees(),
                            natureTopExposed(world,pos))) continue;
            if (!stableReplacement(world,pos,after,s)) continue;
            if (preview && proposed != null){proposed.put(pos,after);previewFoundation(world,pos,after,s,proposed);}
            if (!preview) {
                if(!commitReplacement(world,pos,before,after,s,stroke,true)){
                    if(stroke!=null && stroke.capped)return count;
                    continue;
                }
                
                applyInward(world, snap.face(), pos, before, after, s, stroke);
            }
            count++;
        }
        return count;
    }


    

    private static boolean commitReplacement(ServerWorld world,BlockPos pos,BlockState before,BlockState after,
                                             TerrainBrushSettings s,Stroke stroke){
        return commitReplacement(world,pos,before,after,s,stroke,false);
    }

    /** Only pass true when the exact replacement state was validated immediately
     *  before this call, with no world writes between validation and commit. */
    private static boolean commitReplacement(ServerWorld world,BlockPos pos,BlockState before,BlockState after,
                                             TerrainBrushSettings s,Stroke stroke,boolean placementAlreadyChecked){
        return commitReplacement(world,pos,before,after,s,stroke,placementAlreadyChecked,false);
    }

    /** A state can be reused only if no world-changing operation occurred since
     *  it was read. Never use this shortcut for queued writes or snapshots. */
    private static boolean commitReplacement(ServerWorld world,BlockPos pos,BlockState before,BlockState after,
                                             TerrainBrushSettings s,Stroke stroke,
                                             boolean placementAlreadyChecked,boolean stateAlreadyChecked){
        if(stroke==null || before.equals(after)
                || (!stateAlreadyChecked && !world.getBlockState(pos).equals(before))
                || (!placementAlreadyChecked && !stableReplacement(world,pos,after,s)))return false;
        BlockPos foundation=stableMaterialAt(world,pos,after)?null:foundationPosition(world,pos,after,s);
        // Most strokes are far below the limit. Avoid an extra journal hash
        // probe for every replacement; only check exact membership when a
        // new position (and its optional foundation) might cross the cap.
        int size=stroke.changes.size();
        if(size >= MAX_CHANGED_PER_STROKE - (foundation == null ? 0 : 1)) {
            int extra=(stroke.changes.containsKey(pos)?0:1)
                    +(foundation!=null && !stroke.changes.containsKey(foundation)?1:0);
            if(size+extra>MAX_CHANGED_PER_STROKE){stroke.capped=true;return false;}
        }
        int updateFlags = NeighborUpdatePolicy.flags(stroke.affectOtherBlocks);
        BlockState originalFoundation=null;
        if(foundation!=null){
            originalFoundation=world.getBlockState(foundation);
            if(!originalFoundation.isAir() || !writeVanilla(world,foundation,foundationMaterial(after,s),updateFlags,stroke))return false;
        }
        boolean applied = false;
        boolean directAttempted = false;
        // Experimental opt-in: the same inert, fully opaque, light-equivalent
        // material shortcut can safely accelerate color/tonal/gradient tools.
        // The snapshot, masks, support and height restrictions were already
        // verified above. Complex blocks and any foundations remain vanilla.
        if (stroke.fastChunkWrites && foundation == null
                && stroke.directPairs.allows(before,after,stroke.directCompatibility)
                && before.isFullCube(world,pos) && after.isFullCube(world,pos)) {
            directAttempted = true;
            applied = DirectChunkWriter.writeVerifiedCompatiblePair(world,pos,before,after,stroke.otherToolChunks);
            if (applied) stroke.directChunkWrites++;
            else stroke.directChunkFallbacks++;
        }
        if (!applied) {
            // If a direct writer partially changed the state, do not replace it
            // twice or create a bogus failed undo. Read only after an attempt.
            BlockState live = directAttempted ? world.getBlockState(pos) : before;
            if (live.equals(after)) applied = true;
            else if (live.equals(before)) applied = writeVanilla(world,pos,after,updateFlags,stroke);
        }
        if(!applied){
            if(foundation!=null)writeVanilla(world,foundation,originalFoundation,updateFlags,stroke);
            return false;
        }
        if(foundation!=null){
            stroke.changes.record(foundation, originalFoundation, foundationMaterial(after,s));
        }
        stroke.changes.record(pos, before, after);
        return true;
    }

    

    private static final class TerrainProbe implements ru.gravityforest.terrainmorph.core.NatureWallScan.Probe {
        private record Column(int height, String family, boolean grass, boolean leaves) { }
        private record Observation(NatureBrush.Surface surface, NatureBrush.Context context,
                                   String nearbyRockId) { }
        private final ServerWorld world;
        private NatureBrush.Options preparedNatureOptions;
        private NatureBrush.Options options(TerrainBrushSettings s) {
            if (preparedNatureOptions == null)
                preparedNatureOptions = new NatureBrush.Options(s.natureCliffAngle,
                        s.natureMoisture, s.naturePatchSize, s.natureDetail, s.strength,
                        s.heightMaskEnabled ? s.natureMinY : world.getBottomY(),
                        s.heightMaskEnabled ? s.natureMaxY : world.getTopYInclusive(),
                        s.natureSeed, s.natureFeather,
                        s.natureStrataThickness, s.natureStrataTilt, s.natureGrassMode);
            return preparedNatureOptions;
        }
        // Borrowed only from this scheduler pass. The owner clears references
        // at tick boundaries, so this observer cannot pin unloaded chunks.
        private final LoadedWorldChunkCache chunks;
        // Reuse exact world reads during the observation phase only. All nature
        // observations are collected before the layer begins mutating blocks.
        // Reset on each observationGrid() call, not between adjacent pixels.
        private final ru.gravityforest.terrainmorph.core.LayerReadCache<BlockPos,BlockState> observationReads =
                new ru.gravityforest.terrainmorph.core.LayerReadCache<>(this::readDirect);
        private boolean observationPhase;
        private final BlockPos.Mutable biomeCursor = new BlockPos.Mutable();
        private final BlockPos.Mutable columnCursor = new BlockPos.Mutable();
        private final BlockPos.Mutable scanCursor = new BlockPos.Mutable();
        private final BlockPos.Mutable outsideCursor = new BlockPos.Mutable();
        private final BlockPos.Mutable waterCursor = new BlockPos.Mutable();
        private final ru.gravityforest.terrainmorph.core.BiomeEnvironmentCache<
                net.minecraft.registry.RegistryKey<net.minecraft.world.biome.Biome>> biomeEnvironments;
        private Observation[][] reusableObservations;
        private int[] previousObservationOffsets = new int[0];
        private int previousObservationCount;
        private boolean observationGridFullyDirty;
        private Observation[][] observationGrid(int rows,int columns,int[] offsets,int count) {
            // Between layers the previous one may have changed the terrain.
            // Never carry a cached state into a second capture.
            observationReads.reset();
            observationPhase = true;
            if(reusableObservations==null || reusableObservations.length!=rows
                    || reusableObservations[0].length!=columns) {
                reusableObservations=new Observation[rows][columns];
                previousObservationCount=0;
                observationGridFullyDirty=false;
            } else if(offsets==null || observationGridFullyDirty
                    || previousObservationCount*2>=rows*columns) {
                for(Observation[] row:reusableObservations)java.util.Arrays.fill(row,null);
            } else {
                for(int i=0;i<previousObservationCount;i++) {
                    int offset=previousObservationOffsets[i];
                    reusableObservations[offset/columns][offset%columns]=null;
                }
            }
            if(offsets==null) {
                // Legacy dense captures may write anywhere in the grid.
                previousObservationCount=0;
                observationGridFullyDirty=true;
            } else {
                if(previousObservationOffsets.length<count)
                    previousObservationOffsets=new int[Math.max(count,previousObservationOffsets.length*2+8)];
                System.arraycopy(offsets,0,previousObservationOffsets,0,count);
                previousObservationCount=count;
                observationGridFullyDirty=false;
            }
            return reusableObservations;
        }
        private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Column> columns =
                new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
        private final it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap waterTiles =
                new it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap();
        private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<TerrainFeatureMap.Features> features =
                new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
        private final ru.gravityforest.terrainmorph.core.RockVoteCounter rockVotes =
                new ru.gravityforest.terrainmorph.core.RockVoteCounter();
        private final ru.gravityforest.terrainmorph.core.ChunkReadCache waterScanChunks =
                new ru.gravityforest.terrainmorph.core.ChunkReadCache();
        private final ru.gravityforest.terrainmorph.core.ChunkReadCache.Probe waterChunkLoader;
        private TerrainProbe(ServerWorld world) { this(world,null); }
        private TerrainProbe(ServerWorld world, LoadedWorldChunkCache chunks) {
            this.world=world;
            this.chunks=chunks;
            this.waterChunkLoader=world::isChunkLoaded;
            this.biomeEnvironments=new ru.gravityforest.terrainmorph.core.BiomeEnvironmentCache<>(
                    (x,y,z) -> world.getBiome(biomeCursor.set(x,y,z)).getKey().orElse(null),
                    key -> NatureEnvironment.fromBiome(key == null
                            ? "minecraft:plains" : key.getValue().toString()));
        }

        private BlockState readDirect(BlockPos pos) {
            return chunks==null ? world.getBlockState(pos) : chunks.read(world,pos);
        }

        private BlockState read(BlockPos pos) {
            return observationPhase
                    ? observationReads.read(pos.asLong(),pos)
                    : readDirect(pos);
        }

        private String environment(BlockPos pos,String selected) {
            return biomeEnvironments.resolve(pos.getX(),pos.getY(),pos.getZ(),selected);
        }

        private Column column(int x,int z) {
            long key=ru.gravityforest.terrainmorph.core.NatureObservationKeys.column(x,z);
            Column cached=columns.get(key);
            if(cached!=null || columns.containsKey(key))return cached;
            Column result=null;
            if(world.isChunkLoaded(x>>4,z>>4)) {
                int y=world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
                if(y>=world.getBottomY() && y<=world.getTopYInclusive()) {
                    columnCursor.set(x,y,z);
                    BlockState topState=read(columnCursor);
                    if(topState==null) {
                        columns.put(key,null);
                        return null;
                    }
                    Block block=topState.getBlock();
                    String id=BlockIdCache.id(block);
                    int canopyY=world.getTopY(Heightmap.Type.WORLD_SURFACE,x,z)-1;
                    boolean leaves=false;
                    if(canopyY>=y+2 && canopyY<=world.getTopYInclusive()) {
                        columnCursor.set(x,canopyY,z);
                        BlockState canopy=read(columnCursor);
                        leaves=canopy!=null && BlockIdCache.id(canopy.getBlock()).endsWith("_leaves");
                    }
                    result=new Column(y,MaterialFamily.of(id),id.endsWith(":grass_block"),leaves);
                }
            }
            columns.put(key,result);
            return result;
        }

        private int localOr(int x,int z,int y,int fallback) {
            Integer result=localSurfaceHeight(x,z,y);
            return result==null?fallback:result;
        }

        private double water(BlockPos pos) {
            
            int tx=pos.getX() & ~3, ty=pos.getY() & ~3, tz=pos.getZ() & ~3;
            long key=BlockPos.asLong(tx,ty,tz);
            if(waterTiles.containsKey(key))return waterTiles.get(key);
            scanCursor.set(tx+2,pos.getY(),tz+2);
            double result=waterProximity(world,scanCursor,true,
                    waterScanChunks,waterChunkLoader,chunks,waterCursor);
            waterTiles.put(key,result);
            return result;
        }

        private Observation observe(BlockPos pos,Direction face) {
            boolean vertical=face.getAxis()!=Direction.Axis.Y;
            Column center=column(pos.getX(),pos.getZ());
            int y=pos.getY();
            double slope=90.0,concavity=vertical?wallConcavity(pos,face):0.0;
            boolean underOverhang=!vertical && center!=null && center.height-y>6;
            if(!vertical) {
                int x=pos.getX(), z=pos.getZ();
                int reference=underOverhang?y:center==null?y:center.height;
                int west=underOverhang?localOr(x-2,z,y,reference):height(x-2,z,reference);
                int east=underOverhang?localOr(x+2,z,y,reference):height(x+2,z,reference);
                int north=underOverhang?localOr(x,z-2,y,reference):height(x,z-2,reference);
                int south=underOverhang?localOr(x,z+2,y,reference):height(x,z+2,reference);
                slope=Math.toDegrees(Math.atan(Math.hypot((east-west)/4.0,(south-north)/4.0)));
                double average=(west+east+north+south)/4.0;
                concavity=Math.clamp((average-reference)/5.0,-1.0,1.0);
            }
            double stone=0,soil=0,grass=0,canopy=0,total=0;
            String parentRock="minecraft:stone";
            rockVotes.clear();
            
            for(int dv=-1;dv<=1;dv++)for(int du=-1;du<=1;du++) {
                
                
                int x=pos.getX()+(face.getAxis()==Direction.Axis.X ? 0 : du);
                int z=pos.getZ()+(face.getAxis()==Direction.Axis.Z ? 0 : dv);
                int sampleY=vertical ? y+(face.getAxis()==Direction.Axis.X ? du : dv) : y;
                Column c=column(x,z);
                if(c==null)continue;
                String family=c.family;
                boolean isGrass=c.grass;
                // A vertical sample previously fetched the SAME state twice for
                // rocky materials. Keep one observation per voxel, then reuse its ID.
                String sampledId=null;
                if(vertical) {
                    scanCursor.set(x,sampleY,z);
                    BlockState sampled=read(scanCursor);
                    if(sampled==null)continue;
                    sampledId=BlockIdCache.id(sampled.getBlock());
                    family=MaterialFamily.of(sampledId);
                    isGrass=sampledId.endsWith(":grass_block");
                }
                if(family.equals("natural_stone") || family.equals("sand")
                        || family.equals("terracotta")) {
                    if(family.equals("natural_stone"))stone++;
                    if (!vertical) scanCursor.set(x,c.height,z);
                    BlockState nearby=vertical?null:read(scanCursor);
                    String nearbyId=vertical ? sampledId
                            : nearby==null ? null : BlockIdCache.id(nearby.getBlock());
                    if(nearbyId!=null && GeologyProfile.looksRock(nearbyId))rockVotes.accept(nearbyId);
                }
                if(family.equals("soil") || family.equals("mud") || family.equals("moss"))soil++;
                if(isGrass)grass++;
                if(c.leaves)canopy++;
                total++;
            }
            if(total<=0)total=1;
            parentRock=rockVotes.winnerOr(parentRock);
            
            int centerX=ru.gravityforest.terrainmorph.core.NatureObservationKeys.featureCenter(pos.getX());
            int centerZ=ru.gravityforest.terrainmorph.core.NatureObservationKeys.featureCenter(pos.getZ());
            long featureKey=ru.gravityforest.terrainmorph.core.NatureObservationKeys.column(centerX,centerZ);
            TerrainFeatureMap.Features terrain;
            if(underOverhang)terrain=TerrainFeatureMap.Features.unknown();
            else {
                terrain=features.get(featureKey);
                if(terrain==null) {
                    terrain=TerrainFeatureMap.compute((px,pz)->{
                        Column sampled=column(px,pz);
                        return sampled==null?null:sampled.height;
                    },centerX,centerZ);
                    features.put(featureKey,terrain);
                }
            }
            
            outsideCursor.set(pos.getX(),pos.getY()+1,pos.getZ());
            double openness=world.isSkyVisible(outsideCursor) ? 1.0 : (vertical ? 0.32 : 0.18);
            NatureBrush.Context context=new NatureBrush.Context(openness,canopy/total,stone/total,
                    soil/total,grass/total,terrain);
            NatureBrush.Surface surface=new NatureBrush.Surface(slope,concavity,water(pos),
                    pos.getX(),pos.getY(),pos.getZ());
            return new Observation(surface,context,parentRock);
        }

        


        private Integer localSurfaceHeight(int x,int z,int referenceY) {
            if(!world.isChunkLoaded(x>>4,z>>4))return null;
            int upper=Math.min(world.getTopYInclusive()-1,referenceY+4);
            int lower=Math.max(world.getBottomY(),referenceY-6);
            for(int height=upper;height>=lower;height--) {
                scanCursor.set(x,height,z);
                BlockState state=read(scanCursor);
                if(state!=null && state.isFullCube(world,scanCursor)) {
                    outsideCursor.set(x,height+1,z);
                    BlockState aboveState=read(outsideCursor);
                    if(aboveState!=null && !aboveState.isFullCube(world,outsideCursor)
                            && aboveState.getFluidState().isEmpty())return height;
                }
            }
            return null;
        }

        
        private double wallConcavity(BlockPos center,Direction face) {
            return ru.gravityforest.terrainmorph.core.NatureWallScan.concavity(
                    center.getX(),center.getY(),center.getZ(),
                    face.getOffsetX(),face.getOffsetY(),face.getOffsetZ(),
                    world.getBottomY(),world.getTopYInclusive(),this);
        }

        // Called synchronously by the scanner on the server thread. No temporary
        // BlockPos is allocated; the loaded-chunk cache is shared with capture.
        @Override
        public boolean exposedWallPair(int x,int y,int z,int ox,int oy,int oz) {
            if(chunks==null && (!world.isChunkLoaded(x>>4,z>>4)
                    || !world.isChunkLoaded(ox>>4,oz>>4)))return false;
            scanCursor.set(x,y,z);
            outsideCursor.set(ox,oy,oz);
            BlockState inside=read(scanCursor);
            BlockState outside=read(outsideCursor);
            return inside!=null && outside!=null
                    && inside.isFullCube(world,scanCursor)
                    && !outside.isFullCube(world,outsideCursor);
        }

        private int height(int x,int z,int fallback) {
            Column col=column(x,z);
            return col==null ? fallback : col.height;
        }
    }

    
    private static double waterProximity(ServerWorld world, BlockPos surface, boolean fullScan,
            ru.gravityforest.terrainmorph.core.ChunkReadCache chunkChecks,
            ru.gravityforest.terrainmorph.core.ChunkReadCache.Probe chunkLoader,
            LoadedWorldChunkCache directChunks, BlockPos.Mutable fluidCursor) {
        if (!fullScan) return 0.0;
        // A water tile samples up to 49 columns, normally in 1–4 chunks.
        // Reset between tile scans to avoid using stale loaded status.
        chunkChecks.reset();
        double nearest = 0.0;
        int minY = world.getBottomY(), maxY = world.getTopYInclusive();
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            int dist2 = dx * dx + dz * dz;
            if (dist2 > 16) continue;
            int x = surface.getX() + dx, z = surface.getZ() + dz;
            if (!chunkChecks.isLoaded(x,z,chunkLoader)) continue;
            for (int dy = -2; dy <= 1; dy++) {
                int y=surface.getY()+dy;
                if (y < minY || y > maxY) continue;
                fluidCursor.set(x,y,z);
                // Server-side nature jobs already have a loaded-chunk cache.
                // A block's fluid state is its BlockState#getFluidState; this
                // avoids a second World.getChunk lookup for every water probe.
                // One-off/preview probes retain the vanilla API fallback.
                boolean water;
                if (directChunks == null) {
                    water = world.getFluidState(fluidCursor).isIn(FluidTags.WATER);
                } else {
                    BlockState state = directChunks.read(world,fluidCursor);
                    water = state != null && state.getFluidState().isIn(FluidTags.WATER);
                }
                if (water) {
                    nearest = Math.max(nearest, 1.0 - Math.sqrt(dist2) / 5.0);
                    break;
                }
            }
        }
        return nearest;
    }

    

    private static boolean natureTopExposed(ServerWorld world, BlockPos pos) {
        BlockPos above = pos.up();
        if (above.getY() > world.getTopYInclusive()
                || !world.isChunkLoaded(above.getX() >> 4,above.getZ() >> 4)) return false;
        BlockState state = world.getBlockState(above);
        return !state.isFullCube(world,above) && state.getFluidState().isEmpty();
    }

    
    private static void applyInward(ServerWorld world, Direction face, BlockPos surface,
                                    BlockState original, BlockState target, TerrainBrushSettings settings, Stroke stroke) {
        if (settings.depth <= 1) return;
        applyInward(world,face,surface,original,target,settings,stroke,stroke.inwardCursor);
    }

    private static void applyInward(ServerWorld world, Direction face, BlockPos surface,
                                    BlockState original, BlockState target, TerrainBrushSettings settings,
                                    Stroke stroke, BlockPos.Mutable inwardCursor) {
        if (settings.depth <= 1) return;
        String sourceId = Registries.BLOCK.getId(original.getBlock()).toString();
        String targetId = Registries.BLOCK.getId(target.getBlock()).toString();
        
        if (NatureBrush.isNatureTool(settings.studioTool)
                && !NaturePlacementRules.allowsInward(targetId)) return;
        final int sx=surface.getX(),sy=surface.getY(),sz=surface.getZ();
        final int dx=-face.getOffsetX(),dy=-face.getOffsetY(),dz=-face.getOffsetZ();
        for (int n = 1; n < settings.depth; n++) {
            // Depth 16 used to allocate 15 immutable BlockPos objects per
            // successful surface voxel. Reuse one cursor without changing order.
            BlockPos pos = inwardCursor.set(sx+n*dx,sy+n*dy,sz+n*dz);
            if (!ru.gravityforest.terrainmorph.core.HeightRangeMask.allows(
                    settings.heightMaskEnabled, settings.natureMinY, settings.natureMaxY, pos.getY())) continue;
            if (pos.getY()<world.getBottomY() || pos.getY()>world.getTopYInclusive()
                    || !world.isChunkLoaded(pos.getX()>>4,pos.getZ()>>4)
                    || stroke.changes.containsKey(pos)) continue;
            if (stroke.changes.size() >= MAX_CHANGED_PER_STROKE) {stroke.capped=true;return;}
            BlockState current = world.getBlockState(pos);
            String currentId = Registries.BLOCK.getId(current.getBlock()).toString();
            if (!MaterialFamily.compatible(sourceId,currentId)
                    || !sourceAllowed(settings,currentId)
                    || !targetAllowed(settings,currentId,targetId)
                    || !editable(world,pos,current,settings)) continue;
            BlockState replacement = target;
            if(current.contains(Properties.AXIS) && replacement.contains(Properties.AXIS))
                replacement=replacement.with(Properties.AXIS,current.get(Properties.AXIS));
            if(current.equals(replacement) || !stableReplacement(world,pos,replacement,settings))continue;
            if(!commitReplacement(world,pos,current,replacement,settings,stroke,true) && stroke.capped)return;
        }
    }

    



    private static int applyGradientSnapshot(ServerWorld world, TerrainSnapshot snap, TerrainBrushSettings s,
                                            boolean preview, Stroke stroke,
                                            Map<BlockPos,BlockState> proposed,
                                            GradientMaterialCache sharedMaterials) {
        GradientMaterialCache palettes=sharedMaterials!=null
                ? sharedMaterials : new GradientMaterialCache(world,s);
        List<Block> activeStops=palettes.activeStops();
        if(activeStops.isEmpty())return 0;
        GradientSession session = TerrainEditingSessions.gradient(s.owner);
        if (session == null || !session.worldKey.equals(world.getRegistryKey())
                || !session.palette.equals(activeStops)) {
            if (preview) session = null;
            else {
                session = new GradientSession(world.getRegistryKey(), activeStops);
                TerrainEditingSessions.setGradient(s.owner, session);
            }
        }
        
        
        BlockPos center = snap.positions()[snap.center()][snap.center()];
        // Legacy commands can still estimate travel from snapshot centers. Batched
        // paint jobs set an exact, precomputed position for the entire stroke.
        if(!preview && session!=null && center!=null && !Double.isFinite(s.gradientStrokeProgress)) {
            if(session.lastStampCenter!=null) {
                double distance=Math.sqrt(center.getSquaredDistance(session.lastStampCenter));
                
                
                if(distance<=s.radius*4.0)session.travelled+=distance;
            }
            session.lastStampCenter=center;
        }
        double pathProgress=Double.isFinite(s.gradientStrokeProgress)
                ? Math.clamp(s.gradientStrokeProgress,0.0,1.0)
                : session==null?0.0:
                Math.clamp(session.travelled/Math.max(1.0,s.radius*6.0),0.0,1.0);
        int changed = 0;
        int width = snap.grid().width();
        int[] offsets = snap.paintOffsets();
        int end = offsets == null ? snap.grid().height() * width : snap.paintCount();
        for (int i = 0; i < end; i++) {
            int offset = offsets == null ? i : offsets[i];
            int row = offset / width, col = offset % width;
            int dx = col - snap.center(), dy = row - snap.center();
            if (!insideBrush(s,dx,dy)) continue;
            BlockPos pos = snap.positions()[row][col];
            BlockState before = snap.states()[row][col];
            if (pos == null || before == null || snap.grid().rgb()[row][col] < 0) continue;
            GradientCell old = session == null ? null : session.cells.get(pos);
            BlockState original = old == null ? before : old.original;
            if (old != null && !before.equals(old.current)) continue;
            double relativeX=dx,relativeY=dy;
            double centerDistanceSquared=relativeX*relativeX+relativeY*relativeY;
            // On overlapping stamps prefer the closest brush centre, not a blend
            // of whichever earlier stamp happened to reach this block first.
            if(old!=null && old.distanceSquared<=centerDistanceSquared)continue;
            double radial = BrushFootprint.influence(s.brushShape,dx,dy,s.radius,s.brushHeight);
            // Progress is linear along the full path; the alternate mode goes
            // from the centre to the edge of each stamp.
            double position = s.gradientContinue ? pathProgress : 1.0-radial;
            double curved = 1.0-GradientBezier.apply(1.0-position,s.gradientCurve);
            
            
            GradientMaterialCache.Selection compatible=palettes.forSource(original.getBlock());
            if(compatible.empty())continue;
            Block target=compatible.at(curved,pos.getX(),pos.getY(),pos.getZ());
            if (!validGradientBlock(target, world)) continue;
            BlockState after = target.getDefaultState();
            
            if (original.contains(Properties.AXIS) && after.contains(Properties.AXIS))
                after = after.with(Properties.AXIS, original.get(Properties.AXIS));
            if (!stableReplacement(world,pos,after,s)) continue;
            if (preview) {
                if (!before.equals(after)) {
                    if (proposed != null){proposed.put(pos,after);previewFoundation(world,pos,after,s,proposed);}
                    changed++;
                }
                continue;
            }
            if (stroke == null) return changed;
            if (stroke.changes.size() >= MAX_CHANGED_PER_STROKE && !stroke.changes.containsKey(pos)) {
                stroke.capped = true; return changed;
            }
            if (old == null && session.cells.size() >= MAX_GRADIENT_FIELD) {
                
                
                
                java.util.Iterator<BlockPos> oldest = session.cells.keySet().iterator();
                if (oldest.hasNext()) { oldest.next(); oldest.remove(); }
            }
            if (!before.equals(after) && !commitReplacement(world,pos,before,after,s,stroke,true)) {
                if(stroke.capped)return changed;
                continue;
            }
            GradientCell cell = old;
            if (cell == null) {
                cell = new GradientCell(original, position, centerDistanceSquared);
                session.cells.put(pos, cell);
            }
            cell.influence = position;
            cell.distanceSquared = centerDistanceSquared;
            cell.current = after;
            if (before.equals(after)) continue;
            applyInward(world,snap.face(),pos,before,after,s,stroke);
            changed++;
        }
        return changed;
    }

    



    








    


    private static long distance(int a, int b) {
        long dr = (a >> 16 & 255) - (b >> 16 & 255), dg = (a >> 8 & 255) - (b >> 8 & 255), db = (a & 255) - (b & 255);
        return 3 * dr * dr + 6 * dg * dg + 2 * db * db;
    }

    static int history(ServerCommandSource source) { return TerrainEditHistory.history(source); }

    static int clearHistory(ServerCommandSource source) {
        if(check(source) && editorBusy(source.getPlayer().getUuid()))return 0;
        return TerrainEditHistory.clearHistory(source);
    }


    

    static int biomePaint(ServerCommandSource source,int x,int y,int z,String face,String id) {
        if (!check(source) || editorBusy(source.getPlayer().getUuid())) return 0;
        BiomePainter.Result result = BiomePainter.paint(source, settings(source), x, y, z, face, id);
        if (result.changed() > 0) {
            TerrainEditHistory.invalidateRedo(source);
        }
        biomeFeedback(source, result.message());
        return result.changed();
    }



    private static void biomeFeedback(ServerCommandSource source,String message) {
        UUID playerId = source.getPlayer().getUuid();
        long now = System.currentTimeMillis();
        long previous = BIOME_FEEDBACK_TIMES.getOrDefault(playerId, 0L);
        if (message.startsWith("Изменено") && now - previous < 1500L) return;
        if (message.startsWith("Без изменений") && now - previous < 2500L) return;
        BIOME_FEEDBACK_TIMES.put(playerId, now);
        info(source,"§8[TerraIDE:biome] §f"+message);
    }

    
    static int invalidateRedo(ServerCommandSource source) {
        if(check(source) && editorBusy(source.getPlayer().getUuid()))return 0;
        return TerrainEditHistory.invalidateRedo(source);
    }

    static int undo(ServerCommandSource source) {
        if(check(source) && editorBusy(source.getPlayer().getUuid()))return 0;
        return TerrainEditHistory.undo(source);
    }

    static int redo(ServerCommandSource source) {
        if(check(source) && editorBusy(source.getPlayer().getUuid()))return 0;
        return TerrainEditHistory.redo(source);
    }

    static void info(ServerCommandSource source, String message) {
        // Emit only structured internal events. The client consumes them into
        // the editor's operation timeline and biome status, without chat spam.
        if (message.replaceAll("§[0-9a-fk-orA-FK-OR]", "").startsWith("[TerraIDE:"))
            source.sendFeedback(() -> Text.literal(message), false);
    }
    static void error(ServerCommandSource source, String message) {
        source.sendError(Text.literal(message));
    }
}
