package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable, insertion-ordered block change journal. Persistent history stores
 * packed coordinates and state references in three arrays, rather than keeping
 * a BlockPos and a record object alive for every voxel. The arrays never escape.
 *
 * The caller owns the mapping of long coordinates and state references; this
 * class does not depend on Minecraft and can be tested with ordinary Java.
 */
public final class CompactChangeLog<S> {
    private final long[] coordinates;
    private final Object[] before;
    private final Object[] after;
    private final int size;
    private final boolean reversed;

    private CompactChangeLog(long[] coordinates, Object[] before, Object[] after, int size) {
        this(coordinates,before,after,size,false);
    }

    private CompactChangeLog(long[] coordinates, Object[] before, Object[] after, int size, boolean reversed) {
        this.coordinates = coordinates;
        this.before = before;
        this.after = after;
        this.size = size;
        this.reversed = reversed;
    }

    // Both views are immutable. Repeated undo/redo never chains wrappers.
    CompactChangeLog<S> reversed() {
        return new CompactChangeLog<>(coordinates,before,after,size,!reversed);
    }

    /** Internal ownership transfer from a sealed, never-again-mutated journal.
     *  The logical length may be smaller than the backing-array capacity. */
    static <S> CompactChangeLog<S> takeOwnedArrays(long[] coordinates,
                                                   Object[] before, Object[] after, int size) {
        if (size < 0 || size > coordinates.length || size > before.length || size > after.length)
            throw new IllegalArgumentException("Invalid owned change log length");
        return new CompactChangeLog<>(coordinates, before, after, size);
    }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    // Owned backing arrays can have spare capacity. Never expose that unused
    // tail to history cursors: their valid range is the logical size only.
    private int physicalIndex(int index) {
        if (index < 0 || index >= size) throw new IndexOutOfBoundsException(index);
        return reversed ? size-1-index : index;
    }
    public long coordinateAt(int index) { return coordinates[physicalIndex(index)]; }
    @SuppressWarnings("unchecked")
    public S beforeAt(int index) {
        return (S) before[physicalIndex(index)];
    }
    @SuppressWarnings("unchecked")
    public S afterAt(int index) {
        return (S) after[physicalIndex(index)];
    }

    /** The untouched beginning of a partially executed reverse-ordered undo. */
    public CompactChangeLog<S> prefix(int length) {
        if (length < 0 || length > size()) throw new IndexOutOfBoundsException(length);
        if (length == size()) return this;
        int start = reversed ? size-length : 0;
        return new CompactChangeLog<>(Arrays.copyOfRange(coordinates,start,start+length),
                Arrays.copyOfRange(before,start,start+length),Arrays.copyOfRange(after,start,start+length),
                length,reversed);
    }

    public static final class Builder<S> {
        private long[] coordinates;
        private Object[] before;
        private Object[] after;
        private int size;
        private boolean built;

        public Builder(int capacity) {
            if (capacity < 0) throw new IllegalArgumentException("negative capacity");
            coordinates = new long[capacity];
            before = new Object[capacity];
            after = new Object[capacity];
        }

        public int size() { return size; }
        public boolean isEmpty() { return size == 0; }

        public void add(long packedPosition, S original, S replacement) {
            if (built) throw new IllegalStateException("journal already built");
            Objects.requireNonNull(original, "original");
            Objects.requireNonNull(replacement, "replacement");
            if (size == coordinates.length) {
                int capacity = Math.max(16, coordinates.length + (coordinates.length >> 1) + 1);
                coordinates = Arrays.copyOf(coordinates, capacity);
                before = Arrays.copyOf(before, capacity);
                after = Arrays.copyOf(after, capacity);
            }
            coordinates[size] = packedPosition;
            before[size] = original;
            after[size] = replacement;
            size++;
        }

        /** Transfer backing arrays without another copy when the size is exact. */
        public CompactChangeLog<S> build() {
            if (built) throw new IllegalStateException("journal already built");
            built = true;
            return new CompactChangeLog<>(coordinates.length == size ? coordinates : Arrays.copyOf(coordinates, size),
                    before.length == size ? before : Arrays.copyOf(before, size),
                    after.length == size ? after : Arrays.copyOf(after, size), size);
        }
    }
}
