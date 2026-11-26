package ru.gravityforest.terrainmorph.core;

import java.util.Arrays;
import java.util.function.Function;

/**
 * Bounded, allocation-free memo of block-state reads for ONE synchronous
 * observation phase. A direct-mapped collision is simply a cache miss, never
 * a false hit; null results are cached too. The caller MUST reset between
 * phases in which the world might have changed.
 *
 * No world/chunk objects are stored here. A caller supplies its own reader,
 * which must preserve the already-loaded-chunk restrictions of that caller.
 */
public final class LayerReadCache<P,V> {
    private static final int CAPACITY = 8192;
    private final long[] keys = new long[CAPACITY];
    private final int[] epochs = new int[CAPACITY];
    private final Object[] states = new Object[CAPACITY];
    private final Function<P,V> reader;
    private int epoch = 1;
    private long misses, hits;

    public LayerReadCache(Function<P,V> reader) {
        if (reader == null) throw new IllegalArgumentException("reader");
        this.reader = reader;
    }

    public void reset() {
        if (++epoch == 0) {
            Arrays.fill(epochs, 0);
            epoch = 1;
        }
    }

    /** The packed key must identify the exact position passed to the reader. */
    @SuppressWarnings("unchecked")
    public V read(long packedPosition, P position) {
        long h = packedPosition ^ (packedPosition >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        int index = ((int) h) & (CAPACITY-1);
        if (epochs[index] == epoch && keys[index] == packedPosition) {
            hits++;
            return (V) states[index];
        }
        misses++;
        V current = reader.apply(position);
        keys[index] = packedPosition;
        states[index] = current;
        epochs[index] = epoch;
        return current;
    }

    public long hits() { return hits; }
    public long misses() { return misses; }
}
