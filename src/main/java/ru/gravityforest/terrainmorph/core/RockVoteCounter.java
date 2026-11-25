package ru.gravityforest.terrainmorph.core;

/**
 * Small reusable frequency counter for the 3x3 natural-rock samples.
 * The winning ID is the most frequent rock, with lexicographically smaller IDs
 * winning ties, exactly like sorting a frequency map by (-count, ID).
 * The counter is owned by a single server-thread terrain probe.
 */
public final class RockVoteCounter {
    private String[] ids = new String[9];
    private int[] counts = new int[9];
    private int size;

    public void clear() { size = 0; }

    public void accept(String id) {
        if (id == null) throw new IllegalArgumentException("null rock ID");
        for (int i = 0; i < size; i++) {
            if (ids[i].equals(id)) {
                counts[i]++;
                return;
            }
        }
        if (size == ids.length) {
            ids = java.util.Arrays.copyOf(ids, size * 2);
            counts = java.util.Arrays.copyOf(counts, size * 2);
        }
        ids[size] = id;
        counts[size] = 1;
        size++;
    }

    public String winnerOr(String fallback) {
        if (size == 0) return fallback;
        int best = 0;
        for (int i = 1; i < size; i++) {
            if (counts[i] > counts[best]
                    || (counts[i] == counts[best] && ids[i].compareTo(ids[best]) < 0)) best = i;
        }
        return ids[best];
    }
}
