package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;
import java.util.Objects;

/**
 * Insertion-ordered, primitive-indexed change journal for an ACTIVE paint stroke.
 * Each changed position occupies a slot in three dense arrays. No per-block
 * Change record, BlockPos or boxed Long is allocated. Repeated writes preserve
 * the first before-state and replace only the latest after-state.
 *
 * Not thread-safe: the server owns a journal exclusively for one paint job.
 */
public final class MutableChangeLog<S> {
    private long[] coordinates = new long[64];
    private Object[] originals = new Object[64];
    private Object[] replacements = new Object[64];
    // Open-addressed position -> dense index + 1; zero means empty.
    private int[] table = new int[128];
    private int size;
    private boolean sealed;

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }

    private static int hash(long position) {
        long mixed = position ^ (position >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        mixed ^= mixed >>> 33;
        mixed *= 0xc4ceb9fe1a85ec53L;
        mixed ^= mixed >>> 33;
        return (int) mixed;
    }

    private int slot(long position) {
        int index = hash(position) & (table.length - 1);
        while (table[index] != 0 && coordinates[table[index] - 1] != position)
            index = (index + 1) & (table.length - 1);
        return index;
    }

    public boolean contains(long position) { return table[slot(position)] != 0; }

    @SuppressWarnings("unchecked")
    public S original(long position) {
        int value = table[slot(position)];
        return value == 0 ? null : (S) originals[value - 1];
    }

    @SuppressWarnings("unchecked")
    public S replacement(long position) {
        int value = table[slot(position)];
        return value == 0 ? null : (S) replacements[value - 1];
    }

    public void record(long position, S before, S after) {
        if (sealed) throw new IllegalStateException("journal already sealed");
        Objects.requireNonNull(before, "before");
        Objects.requireNonNull(after, "after");
        int index = slot(position);
        int entry = table[index];
        if (entry != 0) {
            replacements[entry - 1] = after;
            return;
        }
        if (size == coordinates.length) {
            int capacity = coordinates.length + (coordinates.length >> 1);
            coordinates = Arrays.copyOf(coordinates, capacity);
            originals = Arrays.copyOf(originals, capacity);
            replacements = Arrays.copyOf(replacements, capacity);
        }
        coordinates[size] = position;
        originals[size] = before;
        replacements[size] = after;
        size++;
        table[index] = size;
        // At most 50% load to keep collision chains short on long strokes.
        if (size * 2 >= table.length) growTable();
    }

    private void growTable() {
        table = new int[table.length * 2];
        for (int i = 0; i < size; i++) table[slot(coordinates[i])] = i + 1;
    }

    /**
     * Independent snapshot: the mutable journal may still be used afterwards.
     * Large strokes use an exact-size allocation instead of repeatedly growing
     * three arrays and copying hundreds of thousands of entries at completion.
     */
    @SuppressWarnings("unchecked")
    public CompactChangeLog<S> snapshotNetChanges() {
        int capacity = Math.min(size, 4096);
        if (size > 4096) capacity = netCount();
        CompactChangeLog.Builder<S> result = new CompactChangeLog.Builder<>(capacity);
        for (int i = 0; i < size; i++) {
            if (!originals[i].equals(replacements[i]))
                result.add(coordinates[i], (S) originals[i], (S) replacements[i]);
        }
        return result.build();
    }

    private int netCount() {
        int count = 0;
        for (int i = 0; i < size; i++)
            if (!originals[i].equals(replacements[i])) count++;
        return count;
    }

    /**
     * Terminal snapshot for a completed stroke. The common case has no
     * changes restored to their originals, so transfer the three already
     * allocated arrays without copying a million entries. The history uses
     * a logical length, not their possibly larger spare capacity.
     *
     * The journal is sealed: its backing arrays now belong to immutable
     * history and MUST never be modified by another paint operation.
     */
    public CompactChangeLog<S> sealNetChanges() {
        if (sealed) throw new IllegalStateException("journal already sealed");
        int count = netCount();
        if (count == size) {
            sealed = true;
            return CompactChangeLog.takeOwnedArrays(coordinates, originals, replacements, size);
        }
        CompactChangeLog<S> compact = snapshotNetChanges();
        sealed = true;
        return compact;
    }
}
