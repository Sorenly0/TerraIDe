package ru.gravityforest.terrainmorph.core;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** Caches biome-to-environment classification, never block-to-biome sampling. */
public final class BiomeEnvironmentCache<K> {
    @FunctionalInterface
    public interface BiomeLookup<K> {
        K biomeKey(int x, int y, int z);
    }

    private final BiomeLookup<K> lookup;
    private final Function<K, String> classify;
    private final Map<K, String> environments = new HashMap<>();

    public BiomeEnvironmentCache(BiomeLookup<K> lookup, Function<K, String> classify) {
        if (lookup == null || classify == null) throw new IllegalArgumentException("lookup and classify");
        this.lookup = lookup;
        this.classify = classify;
    }

    public String resolve(int x, int y, int z, String selected) {
        if (NatureEnvironment.valid(selected) && !NatureEnvironment.AUTO.equals(selected))
            return selected;
        // getBiome(pos) is sampled at the exact block coordinate: even positions
        // within a single 4x4x4 biome-storage cell can resolve differently near
        // Voronoi boundaries. Never coalesce adjacent block lookups.
        K biome = lookup.biomeKey(x, y, z);
        return environments.computeIfAbsent(biome, classify);
    }

    public void clear() { environments.clear(); }
    public int cachedBiomes() { return environments.size(); }
}
