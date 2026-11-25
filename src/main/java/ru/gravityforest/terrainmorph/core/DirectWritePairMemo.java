package ru.gravityforest.terrainmorph.core;

import java.util.IdentityHashMap;
import java.util.function.BiPredicate;

/**
 * Caches immutable state-to-state compatibility for a single brush stroke.
 * Coordinate-dependent safety checks MUST still be done at the voxel.
 * Null means unseen; false is an explicitly cached denial.
 */
public final class DirectWritePairMemo<T> {
    private static final int MAX_PAIRS = 4096;
    private final IdentityHashMap<T, IdentityHashMap<T, Boolean>> pairs = new IdentityHashMap<>();
    private int count;

    public boolean allows(T before, T after, BiPredicate<T,T> check) {
        IdentityHashMap<T,Boolean> targets = pairs.get(before);
        if (targets != null) {
            Boolean result = targets.get(after);
            if (result != null) return result;
        }
        boolean allowed = check.test(before, after);
        if (count >= MAX_PAIRS) clear();
        targets = pairs.computeIfAbsent(before, key -> new IdentityHashMap<>());
        targets.put(after, allowed);
        count++;
        return allowed;
    }
    public void clear() { pairs.clear(); count = 0; }
    public int size() { return count; }
}
