package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Short-lived cache of the position-dependent "open neighbor" predicate.
 * A brush slice may test the same lateral voxel from four different centers.
 * Consecutive read-only slices in one server pass can also reuse the two
 * normal neighbors. Reset before writes, at anchor changes and pass exit.
 * Holds immutable states, never chunks or worlds. Always verify the full key.
 */
final class LayerNeighborVisibilityCache {
    private static final int CAPACITY = 4096;
    private final long[] keys = new long[CAPACITY];
    private final int[] generations = new int[CAPACITY];
    private final boolean[] isOpen = new boolean[CAPACITY];
    // A lateral visibility probe has already read this neighbor's actual
    // BlockState. Reuse it when the capture reaches the same center, instead
    // of asking the WorldChunk for that position twice.
    private final BlockState[] observedStates = new BlockState[CAPACITY];
    private int generation = 1;
    private int entries;
    private int centerMissStreak;
    private boolean volume;
    private int stepX, stepY, stepZ;

    // The 33x33 plane plus its lateral border fits in 35x35 slots.
    // Three consecutive planes fit in 4096 slots, including the two
    // normal neighbors. The mask wraps older planes out of the window.
    void beginLayer(int axis, boolean reuseVolume) {
        int sx = axis == 0 ? 1225 : 1;
        int sy = axis == 1 ? 1225 : 35;
        int sz = axis == 2 ? 1225 : axis == 0 ? 1 : 35;
        if (!reuseVolume || !volume || sx != stepX || sy != stepY) reset();
        stepX = sx;
        stepY = sy;
        stepZ = sz;
        volume = reuseVolume;
    }

    boolean volume() { return volume; }

    // One projection per center. Probe the leading face first; the other
    // five positions are usually present already on buried layers. Move the
    // cursor only on misses. Height boundaries are closed, as in openAt.
    boolean exposed(ServerWorld world, int x, int y, int z, int minY, int maxY,
                    BlockPos.Mutable cursor, Direction first, LoadedWorldChunkCache chunks) {
        int base = x*stepX + y*stepY + z*stepZ;
        int dx = first.getOffsetX(), dy = first.getOffsetY(), dz = first.getOffsetZ();
        return (y+dy >= minY && y+dy <= maxY &&
                probe(world,cursor,chunks,base + dx*stepX + dy*stepY + dz*stepZ,x+dx,y+dy,z+dz))
            || (dy != -1 && y > minY && probe(world,cursor,chunks,base-stepY,x,y-1,z))
            || (dy != 1 && y < maxY && probe(world,cursor,chunks,base+stepY,x,y+1,z))
            || (dz != -1 && probe(world,cursor,chunks,base-stepZ,x,y,z-1))
            || (dz != 1 && probe(world,cursor,chunks,base+stepZ,x,y,z+1))
            || (dx != -1 && probe(world,cursor,chunks,base-stepX,x-1,y,z))
            || (dx != 1 && probe(world,cursor,chunks,base+stepX,x+1,y,z));
    }

    private boolean probe(ServerWorld world, BlockPos.Mutable cursor, LoadedWorldChunkCache chunks,
                          int index, int x, int y, int z) {
        int slot = index & (CAPACITY - 1);
        long key = BlockPos.asLong(x,y,z);
        if (generations[slot] == generation && keys[slot] == key) return isOpen[slot];
        cursor.set(x,y,z);
        return observe(world,cursor,chunks,slot,key);
    }

    void reset() {
        volume = false;
        entries = 0;
        centerMissStreak = 0;
        if (++generation == 0) {
            java.util.Arrays.fill(generations, 0);
            generation = 1;
        }
    }

    /**
     * Called for the main (paintable) sample of the capture. A layer with no
     * blocked faces has never cached lateral neighbors, so its common
     * exposed-surface path keeps a direct read with no hash lookup.
     *
     * A long run of cache misses also switches to direct reads until the
     * visibility scan encounters another buried/side-facing patch.
     */
    BlockState readCenter(ServerWorld world, BlockPos.Mutable pos, LoadedWorldChunkCache chunks) {
        if (entries == 0 || centerMissStreak >= 16) return chunks.read(world, pos);
        long key = BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ());
        int slot = slot(pos, key);
        if (generations[slot] == generation && keys[slot] == key) {
            centerMissStreak = 0;
            return observedStates[slot];
        }
        centerMissStreak++;
        return chunks.read(world, pos);
    }

    private int slot(BlockPos pos, long key) {
        if (volume)
            return (pos.getX()*stepX + pos.getY()*stepY + pos.getZ()*stepZ) & (CAPACITY - 1);
        long mixed = key ^ (key >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        mixed ^= mixed >>> 33;
        return (int) mixed & (CAPACITY - 1);
    }

    boolean open(ServerWorld world, BlockPos.Mutable pos, LoadedWorldChunkCache chunks) {
        long key = BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ());
        int slot = slot(pos, key);
        if (generations[slot] == generation && keys[slot] == key)
            return isOpen[slot];
        return observe(world,pos,chunks,slot,key);
    }

    private boolean observe(ServerWorld world, BlockPos.Mutable pos, LoadedWorldChunkCache chunks,
                            int slot, long key) {
        BlockState state = chunks.read(world, pos);
        boolean open = state != null && (state.isAir() || SurfaceSampler.openBrushNeighbor(world, pos, state));
        if (generations[slot] != generation || keys[slot] != key) entries++;
        keys[slot] = key;
        isOpen[slot] = open;
        observedStates[slot] = state;
        generations[slot] = generation;
        centerMissStreak = 0;
        return open;
    }
}
