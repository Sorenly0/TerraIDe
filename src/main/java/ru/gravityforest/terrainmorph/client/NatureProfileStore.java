package ru.gravityforest.terrainmorph.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import ru.gravityforest.terrainmorph.core.NatureSettingsProfile;

final class NatureProfileStore {
    private final Map<String, int[]> profiles = new HashMap<>();

    void save(String toolId, int[] values) {
        profiles.put(toolId, NatureSettingsProfile.sanitize(values));
    }
    int[] load(String toolId) {
        int[] values = profiles.get(toolId);
        return values == null ? null : NatureSettingsProfile.sanitize(values);
    }
    void clear() { profiles.clear(); }
    Set<Map.Entry<String, int[]>> entries() { return Map.copyOf(profiles).entrySet(); }
}
