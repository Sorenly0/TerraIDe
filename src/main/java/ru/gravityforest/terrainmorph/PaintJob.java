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
import ru.gravityforest.terrainmorph.TerrainMorphMod.TerrainProbe;

/** Server-thread-owned stroke state and workspace lifetime. */
final class PaintJob implements AutoCloseable {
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
    SnapshotFilter.Pending pendingFilter;
    int asyncSubmitted,asyncApplied,asyncStale,asyncWaitPasses;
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
    void discardFilter() { if(pendingFilter!=null) { pendingFilter.cancel(); pendingFilter=null; } }
    void advanceAnchor() {
        discardFilter();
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
        discardFilter();
        completedLayers++;
        if(++normal>settings.radius)advanceAnchor();
    }
    void clearPassCaches() {
        layerWorkspace.worldChunks.clear();
        singleLayerWorldChunks.clear();
        stroke.otherToolChunks.clear();
    }
    @Override public void close() { discardFilter(); chunkWindow.close(); clearPassCaches(); }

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
}
