package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;

/**
 * Exact visited-voxel set optimized for spatially coherent 3D brush strokes.
 *
 * A flat long hash set stores a 64-bit world position and an empty hash slot
 * for almost every voxel. Here one indexed 16x16x16 section uses only 512
 * bytes for up to 4096 distinct voxels. Sparse sections pack the first five
 * local positions into one long to avoid allocating a bitmap when
 * a stroke just clips the corner of a section.
 *
 * Uses the same world-border-compatible section coordinates as
 * ChunkSectionBatch.sectionKey. Not thread-safe; owned by one paint job.
 */
public final class SectionVoxelVisitSet {
    private static final int SPARSE_LIMIT = 5;
    private static final long LOCAL_MASK = 0xfffL;
    private static final int BITSET_WORDS = 4096 / Long.SIZE;

    private static final class Section {
        // Five 12-bit local coordinates fit in one long. A section touched
        // only a few times therefore needs no secondary allocation at all.
        private long sparsePacked;
        private int sparseCount;
        private long[] dense;

        // A reset retains the previously allocated dense bitmap for the next
        // pass. It avoids thousands of tiny section/bitmap allocations when a
        // nature stroke clears its visited set between groups of stamps.
        void reset() {
            sparsePacked = 0L;
            sparseCount = 0;
            if (dense != null) Arrays.fill(dense, 0L);
        }

        boolean contains(int local) {
            if (dense != null)
                return (dense[local >>> 6] & (1L << (local & 63))) != 0;
            for (int i = 0; i < sparseCount; i++)
                if (((sparsePacked >>> (i * 12)) & LOCAL_MASK) == local) return true;
            return false;
        }

        /** Consecutive X or Z positions within this section (never cross its edge). */
        long rowBits(int local, int length, boolean alongZ) {
            if (dense != null) {
                if (!alongZ) return (dense[local >>> 6] >>> (local & 63)) & ((1L << length) - 1);
                // Four Z positions at a fixed X occupy bits 0,16,32,48
                // after alignment. Compress those four lanes into one nibble.
                long result = 0;
                for (int i = 0; i < length;) {
                    int bit = local + (i << 4);
                    int lane = (bit >>> 4) & 3;
                    int take = Math.min(length - i, 4 - lane);
                    long lanes = (dense[bit >>> 6] >>> (bit & 15)) & 0x0001000100010001L;
                    long nibble = (lanes * 0x0001000200040008L) >>> 48;
                    result |= ((nibble >>> lane) & ((1L << take) - 1)) << i;
                    i += take;
                }
                return result;
            }
            long result = 0;
            int stride = alongZ ? 16 : 1;
            for (int i = 0; i < sparseCount; i++) {
                int bit = (int)((sparsePacked >>> (i * 12)) & LOCAL_MASK);
                int delta = bit - local;
                if (delta >= 0 && delta < length * stride && delta % stride == 0)
                    result |= 1L << (delta / stride);
            }
            return result;
        }

        boolean add(int local) {
            if (dense != null) {
                int word = local >>> 6;
                long mask = 1L << (local & 63);
                if ((dense[word] & mask) != 0) return false;
                dense[word] |= mask;
                return true;
            }
            for (int i = 0; i < sparseCount; i++)
                if (((sparsePacked >>> (i * 12)) & LOCAL_MASK) == local) return false;
            if (sparseCount < SPARSE_LIMIT) {
                sparsePacked |= (long) local << (sparseCount++ * 12);
                return true;
            }
            // Convert on the sixth distinct voxel. The 512-byte bitmap then
            // tracks all 4096 possible positions with no further allocations.
            dense = new long[BITSET_WORDS];
            for (int i = 0; i < sparseCount; i++) {
                int bit = (int) ((sparsePacked >>> (i * 12)) & LOCAL_MASK);
                dense[bit >>> 6] |= 1L << (bit & 63);
            }
            sparsePacked = 0L;
            dense[local >>> 6] |= 1L << (local & 63);
            return true;
        }
    }

    private long[] keys = new long[64];
    private Section[] sections = new Section[64];
    // Stale table entries remain allocated between modest clears. A generation
    // check makes them invisible until reused and reset on the first insertion.
    private int[] generations = new int[64];
    private int generation = 1;
    private int sectionCount;
    private int size;
    // A brush visits many consecutive voxels inside one section. Reuse the
    // previous section lookup for both the contains() probe and its later add().
    private boolean hotValid;
    private long hotKey;
    private int hotSlot;
    private Section hotSection;

    public int size() { return size; }
    public int sectionCount() { return sectionCount; }

    private static int hash(long key) {
        key ^= key >>> 33;
        key *= 0xff51afd7ed558ccdL;
        key ^= key >>> 33;
        key *= 0xc4ceb9fe1a85ec53L;
        key ^= key >>> 33;
        return (int) key;
    }

    private int slot(long key) {
        int index = hash(key) & (keys.length - 1);
        while (generations[index] == generation && keys[index] != key)
            index = (index + 1) & (keys.length - 1);
        return index;
    }

    private void grow() {
        long[] oldKeys = keys;
        Section[] oldSections = sections;
        int[] oldGenerations = generations;
        keys = new long[oldKeys.length * 2];
        sections = new Section[keys.length];
        generations = new int[keys.length];
        // Preserve only live entries. Sections from older epochs are not
        // carried across a resize, preventing stale coordinates resurfacing.
        for (int i = 0; i < oldSections.length; i++) {
            if (oldGenerations[i] == generation) {
                int index = slot(oldKeys[i]);
                keys[index] = oldKeys[i];
                sections[index] = oldSections[i];
                generations[index] = generation;
            }
        }
    }

    private static int localIndex(int x, int y, int z) {
        return ((y & 15) << 8) | ((z & 15) << 4) | (x & 15);
    }

    private Section lookup(long key) {
        if (hotValid && hotKey == key) return hotSection;
        int index = slot(key);
        hotKey = key;
        hotSlot = index;
        hotSection = generations[index] == generation ? sections[index] : null;
        hotValid = true;
        return hotSection;
    }

    public boolean contains(int x, int y, int z) {
        Section section = lookup(ChunkSectionBatch.sectionKey(x, y, z));
        return section != null && section.contains(localIndex(x, y, z));
    }

    /** Bit i identifies a visited coordinate i blocks along +X or +Z.
     * At most four or five section probes replace up to 63 individual lookups.
     * Missing sections are entirely unvisited; this method never inserts entries.
     */
    public long visitedRowBits(int x, int y, int z, int length, boolean alongZ) {
        if (length < 0 || length > 63) throw new IllegalArgumentException("row length");
        long result = 0;
        int offset = 0;
        while (offset < length) {
            int segment = Math.min(length - offset, 16 - ((alongZ ? z : x) & 15));
            Section section = lookup(ChunkSectionBatch.sectionKey(x,y,z));
            if (section != null) result |= section.rowBits(localIndex(x,y,z),segment,alongZ) << offset;
            offset += segment;
            if (alongZ) z += segment; else x += segment;
        }
        return result;
    }

    /** Returns true only if this voxel has never been visited since clear(). */
    public boolean add(int x, int y, int z) {
        long key = ChunkSectionBatch.sectionKey(x, y, z);
        Section section = lookup(key);
        int index = hotSlot;
        if (section == null) {
            // At most 50% occupied: the hash table never fills up.
            if ((sectionCount + 1) * 2 >= sections.length) {
                grow();
                index = slot(key);
                hotSlot = index;
            }
            section = sections[index];
            if (section == null) section = new Section();
            else section.reset();
            sections[index] = section;
            keys[index] = key;
            generations[index] = generation;
            hotSection = section;
            sectionCount++;
        }
        if (!section.add(localIndex(x, y, z))) return false;
        size++;
        return true;
    }

    /**
     * Clear in constant time for normally sized strokes; Section.reset is
     * deferred until a slot is reused. Retaining a very large sparse table
     * would waste memory, so enormous strokes still release their storage.
     */
    public void clear() {
        if (sections.length > 8192) {
            keys = new long[64];
            sections = new Section[64];
            generations = new int[64];
            generation = 1;
        } else if (++generation == 0) {
            Arrays.fill(generations, 0);
            generation = 1;
        }
        size = 0;
        sectionCount = 0;
        hotValid = false;
        hotSection = null;
    }
}
