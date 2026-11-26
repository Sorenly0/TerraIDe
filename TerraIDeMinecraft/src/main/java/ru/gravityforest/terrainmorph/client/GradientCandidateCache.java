package ru.gravityforest.terrainmorph.client;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import ru.gravityforest.terrainmorph.core.GradientHelp;

/**
 * Reuses the eligible material catalog while RGB/HSV values change.
 * Caller controls invalidation through filter/texture keys and world identity.
 * An editor owns one instance; it is cleared when the screen closes.
 */
public final class GradientCandidateCache {
    /** Exact immutable filter identity; hash collisions cannot reuse a wrong catalog. */
    public record Key(String search, String sourceMask, Set<String> sourceBlocks,
                      boolean showGlazed, long textureRevision) {
        public Key {
            sourceBlocks = Set.copyOf(sourceBlocks);
        }
    }

    private Key key;
    private Object world;
    private List<GradientHelp.Sample> samples = List.of();

    public List<GradientHelp.Sample> resolve(Key key, Object world,
                                              Supplier<List<GradientHelp.Sample>> catalog) {
        if (!Objects.equals(this.key, key) || this.world != world) {
            List<GradientHelp.Sample> result = List.copyOf(catalog.get());
            samples = result;
            this.key = key;
            this.world = world;
        }
        return samples;
    }

    public void clear() {
        key = null;
        world = null;
        samples = List.of();
    }
}
