package ru.gravityforest.terrainmorph;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import ru.gravityforest.terrainmorph.TerrainEditHistory.Change;

final class TerrainEditingSessions {
    private static final Map<UUID, TerrainBrushSettings> SETTINGS = new HashMap<>();
    private static final Map<UUID, Stroke> DRAWING = new HashMap<>();
    private static final Map<UUID, GradientSession> GRADIENT_SESSIONS = new HashMap<>();
    private TerrainEditingSessions() { }

    static TerrainBrushSettings settings(UUID id) { return SETTINGS.computeIfAbsent(id, TerrainBrushSettings::new); }
    static void startStroke(UUID id, Stroke stroke) { DRAWING.put(id, stroke); }
    static Stroke currentStroke(UUID id) { return DRAWING.get(id); }
    static Stroke finishStroke(UUID id) { return DRAWING.remove(id); }
    static GradientSession gradient(UUID id) { return GRADIENT_SESSIONS.get(id); }
    static void setGradient(UUID id, GradientSession session) { GRADIENT_SESSIONS.put(id, session); }
    static void clearGradient(UUID id) { GRADIENT_SESSIONS.remove(id); }
    static void clearPlayer(UUID id) {
        SETTINGS.remove(id);
        DRAWING.remove(id);
        GRADIENT_SESSIONS.remove(id);
    }

    static final class Stroke {
        final RegistryKey<World> worldKey;
        final StrokeChanges changes = new StrokeChanges();
        final ru.gravityforest.terrainmorph.core.VanillaWriteSampler vanillaWrites =
                new ru.gravityforest.terrainmorph.core.VanillaWriteSampler();
        // One cache per running stroke; WorldChunk refs are cleared each scheduler
        // pass. This also enables safe direct writes for compatible color tools.
        final LoadedWorldChunkCache otherToolChunks = new LoadedWorldChunkCache();
        // Depth painting uses one cursor for every inward voxel of this stroke.
        // It is distinct from the mutable surface/scan cursor and never escapes.
        final BlockPos.Mutable inwardCursor = new BlockPos.Mutable();
        final ru.gravityforest.terrainmorph.core.DirectWritePairMemo<BlockState> directPairs =
                new ru.gravityforest.terrainmorph.core.DirectWritePairMemo<>();
        // Allocated once, not per voxel; only immutable state attributes belong
        // here. Full-cube checks still run at the specific block position.
        final java.util.function.BiPredicate<BlockState,BlockState> directCompatibility;
        int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
        BlockPos last3d;
        Direction lastFace;
        boolean capped;
        long batchedCandidates;
        long batchedWrites;
        long batchedConflicts;
        long directChunkWrites;
        long directChunkFallbacks;
        int batchedSections;
        final boolean affectOtherBlocks;
        final boolean fastChunkWrites;
        Stroke(RegistryKey<World> worldKey, boolean affectOtherBlocks) {
            this(worldKey, affectOtherBlocks, false);
        }
        Stroke(RegistryKey<World> worldKey, boolean affectOtherBlocks, boolean fastChunkWrites) {
            this.worldKey = worldKey;
            this.affectOtherBlocks = affectOtherBlocks;
            this.fastChunkWrites = fastChunkWrites && !affectOtherBlocks;
            this.directCompatibility = (before,after) ->
                    ru.gravityforest.terrainmorph.core.DirectChunkWritePolicy.allows(
                            this.fastChunkWrites,this.affectOtherBlocks,
                            BlockIdCache.id(before.getBlock()),BlockIdCache.id(after.getBlock()))
                    && before.getLuminance() == after.getLuminance()
                    && before.getOpacity() == after.getOpacity()
                    && !before.hasBlockEntity() && !after.hasBlockEntity()
                    && before.getFluidState().isEmpty() && after.getFluidState().isEmpty();
        }
    }

    static final class GradientCell {
        final BlockState original;
        BlockState current;
        double influence;
        double distanceSquared;
        GradientCell(BlockState original, double influence, double distanceSquared) {
            this.original = original;
            this.current = original;
            this.influence = influence;
            this.distanceSquared = distanceSquared;
        }
    }
    static final class GradientSession {
        final RegistryKey<World> worldKey;
        final List<Block> palette;
        final Map<BlockPos,GradientCell> cells = new LinkedHashMap<>(128, 0.75f, true);
        BlockPos lastStampCenter;
        double travelled;
        GradientSession(RegistryKey<World> worldKey, List<Block> palette) {
            this.worldKey = worldKey;
            this.palette = List.copyOf(palette);
        }
    }


}
