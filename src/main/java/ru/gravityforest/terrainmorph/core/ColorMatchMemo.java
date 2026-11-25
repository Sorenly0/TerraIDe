package ru.gravityforest.terrainmorph.core;

import java.util.HashMap;
import java.util.Map;

/** Stroke-scoped memo for target material searches by source block and desired RGB.
 *  Avoids allocating a combined "source-id:color" String for each voxel.
 *  A cached null is distinct from a cache miss. */
public final class ColorMatchMemo<K,V> {
    private final Map<K,Map<Integer,V>> matches = new HashMap<>();
    private int size;

    public boolean contains(K source, int targetRgb) {
        Map<Integer,V> colors = matches.get(source);
        return colors != null && colors.containsKey(targetRgb);
    }

    public V get(K source, int targetRgb) {
        Map<Integer,V> colors = matches.get(source);
        return colors == null ? null : colors.get(targetRgb);
    }

    public void put(K source, int targetRgb, V match) {
        Map<Integer,V> colors = matches.computeIfAbsent(source,ignored -> new HashMap<>());
        if (!colors.containsKey(targetRgb)) size++;
        colors.put(targetRgb,match);
    }

    public int size() { return size; }

    public void clear() {
        matches.clear();
        size = 0;
    }
}
