package ru.gravityforest.terrainmorph.core;

import java.util.HashMap;
import java.util.List;

/** Frozen nature-material lookup for the lifetime of a brush stroke.
 * Exact tuple keys preserve all red-bed and environmental restrictions.
 * Avoids repeatedly allocating geology arrays, streams and mapped lists.
 */
public final class NaturePaletteMemo {
    private record Key(String role, String environment, String source,
                       String nearbyRock, String geologyMode) { }
    private final HashMap<Key,List<String>> entries = new HashMap<>();
    private static final int LIMIT = 1024;

    public List<String> compatible(String role, String environment, String source,
                                   String nearbyRock, String geologyMode) {
        Key key = new Key(role,environment,source,nearbyRock,geologyMode);
        List<String> result = entries.get(key);
        if (result != null) return result;
        result = GeologyProfile.compatible(role,environment,source,nearbyRock,geologyMode);
        // Bound memory even when the brush crosses a very heterogeneous area.
        // The values are immutable lists and depend only on the key tuple.
        if (entries.size() >= LIMIT) entries.clear();
        entries.put(key,result);
        return result;
    }

    public int size() { return entries.size(); }
}
