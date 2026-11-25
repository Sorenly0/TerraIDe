package ru.gravityforest.terrainmorph.core;

import java.util.IdentityHashMap;

/** Short-lived tri-state identity memo: null means unknown, false is cached. */
public final class IdentityDecisionMemo<T> {
    private final IdentityHashMap<T,Boolean> values = new IdentityHashMap<>();
    private Object context;

    /** A different per-stroke configuration invalidates the entire cache. */
    public Boolean get(Object currentContext, T key) {
        if (context != currentContext) {
            values.clear();
            context = currentContext;
        }
        return values.get(key);
    }

    public void put(T key, boolean result) { values.put(key,result); }
    public void clear() { values.clear(); context = null; }
    public int size() { return values.size(); }
}
