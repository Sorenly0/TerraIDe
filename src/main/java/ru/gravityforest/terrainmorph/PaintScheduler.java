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
import static ru.gravityforest.terrainmorph.TerrainMorphMod.*;
import static ru.gravityforest.terrainmorph.SingleBrushEngine.applySingleBrushLayerFast;
import static ru.gravityforest.terrainmorph.SnapshotBrushEngine.applySnapshot;

/** Owns network intake, active strokes, tick fairness and completion. Server thread only. */
final class PaintScheduler implements AutoCloseable {
    private final ColorCatalog catalog;
    PaintScheduler(ColorCatalog catalog) { this.catalog=catalog; }
    void startTick() { paintTickStartedNs=System.nanoTime(); }
    void disconnect(UUID id) {
        INCOMING_STROKES.remove(id);
        PaintJob removed=ACTIVE_PAINT_JOBS.remove(id);
        if(removed!=null)removed.close();
        PAINT_PROFILES.remove(id);
    }
    @Override public void close() {
        for(PaintJob job:ACTIVE_PAINT_JOBS.values())job.close();
        ACTIVE_PAINT_JOBS.clear();INCOMING_STROKES.clear();PAINT_PROFILES.clear();
        paintTickStartedNs=0;paintStarvedTicks=0;
    }
    private final Map<UUID, PendingPaintStroke<
            PaintStrokePayload.Stamp, net.minecraft.registry.RegistryKey<World>>> INCOMING_STROKES = new HashMap<>();
    private final Map<UUID, PaintJob> ACTIVE_PAINT_JOBS = new LinkedHashMap<>();
    private final Map<UUID,ru.gravityforest.terrainmorph.core.PaintStrokeProfile> PAINT_PROFILES = new HashMap<>();
    private long paintTickStartedNs;
    private static final int MAX_LAYERS_PER_TICK = 8192;
    // A single-block painter has a cheap direct path and can process more layers
    // before yielding. Expensive color filters retain the conservative budget.
    private static final int MAX_SINGLE_LAYERS_PER_TICK = 8192;

    int paintProfile(ServerCommandSource source) {
        if (!check(source)) return 0;
        UUID id=source.getPlayer().getUuid();
        PaintJob active=ACTIVE_PAINT_JOBS.get(id);
        if(active!=null) {
            info(source,"§8[TerraIDE:profile] §7Мазок в обработке; "+active.completedLayers+" / "+active.totalLayers+" слоёв, "+active.stroke.changes.size()+" блоков; полностью перекрытых слоёв "+active.layerWorkspace.skippedCoveredLayers+", ожиданий чанков "+active.chunkWindow.waitingPasses()+", фоновые фильтры "+active.asyncApplied+"/"+active.asyncSubmitted+", повторных расчётов "+active.asyncStale+".");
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

    private void sendPaintProgress(ServerPlayerEntity player,int percent,boolean busy,int changed) {
        ServerPlayNetworking.send(player,new PaintProgressPayload(percent,busy,changed));
    }

    void receivePaintChunk(MinecraftServer server,ServerPlayerEntity player,PaintStrokePayload payload) {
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
                : candidates(catalog,player.getEntityWorld(),frozen,pending.get(0).face());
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
    long remainingTickNanos(long now) {
        if (paintTickStartedNs == 0L) return 0L;
        return Math.max(0L,ru.gravityforest.terrainmorph.core.PaintTickBudget.MAX_TICK_NS
                - Math.max(0L,now-paintTickStartedNs));
    }

    boolean editorBusy(UUID playerId) {
        return ACTIVE_PAINT_JOBS.containsKey(playerId) || TerrainEditHistory.isBusy(playerId);
    }

    private int paintStarvedTicks;

    void tickPaintJobs(MinecraftServer server) {
        if(ACTIVE_PAINT_JOBS.isEmpty()) { paintStarvedTicks=0; return; }
        long now=System.nanoTime();
        boolean oneDirect=ACTIVE_PAINT_JOBS.size()==1
                && ACTIVE_PAINT_JOBS.values().iterator().next().sampledSinglePositions!=null;
        long start=paintTickStartedNs==0?now:paintTickStartedNs;
        long deadline=ru.gravityforest.terrainmorph.core.PaintTickBudget.paintDeadline(start,now,oneDirect);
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

    private void processPaintJobs(MinecraftServer server,long deadline) {
        processPaintJobs(server,deadline,false);
    }

    private void processPaintJobs(MinecraftServer server,long deadline,boolean rescue) {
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
            if(player==null) { job.close();jobs.remove();continue; }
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
                    if(job.pendingFilter!=null && !job.pendingFilter.ready()) { job.asyncWaitPasses++; break; }
                    PaintStrokePayload.Stamp stamp=job.stamps.get(job.index);
                    BlockPos anchor=stamp.pos();
                    Direction face=stamp.face();
                    // Hold only the current coordinate window, independent of camera position.
                    // Missing chunks are requested asynchronously by vanilla tickets.
                    // Never consume a layer while its required terrain is unavailable.
                    if(job.preparedAnchor!=job.index) {
                        if(job.chunkWindow.prepareBrush(job.stamps,job.index,job.settings)) job.probe=null;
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
                                        catalog,world,anchor,face,job.normal,brushLayer,job.settings,
                                        job.sampledNaturePositions,job.layerWorkspace);
                            } finally {
                                job.captureNanos += System.nanoTime() - captureStart;
                            }
                            if(snapshot!=null) {
                                int[][] prepared=null;
                                if(job.pendingFilter!=null) {
                                    // Re-capture live world state after the worker completes.
                                    // Changed samples/families are never used for a stale write.
                                    prepared=job.pendingFilter.validated(snapshot,job.snapshotScratch);
                                    job.pendingFilter=null;
                                    if(prepared!=null)job.asyncApplied++;
                                    else job.asyncStale++;
                                } else {
                                    var pending=SnapshotFilter.tryStart(snapshot,job.settings,job.snapshotScratch,jobDeadline);
                                    if(pending!=null) {
                                        job.pendingFilter=pending;
                                        job.asyncSubmitted++;
                                        // Do not consume this layer until its result is ready.
                                        break;
                                    }
                                }
                                List<MaterialCandidate> candidates=job.candidatesByFace.computeIfAbsent(face,
                                        f->candidates(catalog,world,job.settings,f));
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
                                            job.snapshotScratch,prepared);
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
                job.clearPassCaches();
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
            if(rescue || System.nanoTime()>=deadline)break;
        }
        // Rotate the first remaining job even when a slow layer exhausted the tick.
        if(ACTIVE_PAINT_JOBS.size()>1) {
            var first=ACTIVE_PAINT_JOBS.entrySet().iterator().next();
            UUID id=first.getKey();
            PaintJob next=first.getValue();
            ACTIVE_PAINT_JOBS.remove(id);
            ACTIVE_PAINT_JOBS.put(id,next);
        }
    }

    private void finishPaintJob(ServerPlayerEntity player,PaintJob job) {
        job.close();
        ServerCommandSource source=player.getCommandSource();
        completeStroke(source,job.stroke,job.settings.studioTool);
        if(job.stroke.capped)
            player.sendMessage(Text.literal("§eTerraIDE: достигнут лимит изменений мазка (1 000 000 блоков). Записанная часть сохранена в Undo."),false);
        // A no-op stroke is normal (masks, identical materials, overlapping
        // targets). Finish silently; the history still records net changes.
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
                job.layerWorkspace.skippedCoveredLayers,job.asyncSubmitted,job.asyncApplied,job.asyncStale,job.asyncWaitPasses));
        sendPaintProgress(player,100,false,job.stroke.changes.size());
    }





}
