package ru.gravityforest.terrainmorph.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Reusable material median tally with a uniform-patch fast path.
 *
 * A large share of terrain pixels have only one material in their kernel.
 * Those neighborhoods never touch a HashMap. The first differing material
 * upgrades the tally to the exact legacy HashMap.merge representation, so
 * both mixed-material voting and tie-breaking remain unchanged.
 */
public final class MaterialVoteHistogram<T> {
    private final HashMap<T,Integer> frequencies = new HashMap<>();
    private T first;
    private int firstCount;
    private boolean mixed;

    public void clear() {
        // Delay clearing the map until a mixed neighborhood actually needs it.
        // Its previous capacity is preserved, matching HashMap.clear behavior.
        first = null;
        firstCount = 0;
        mixed = false;
    }

    public void add(T material) {
        if (firstCount == 0) {
            first = material;
            firstCount = 1;
            return;
        }
        if (!mixed) {
            if (first == material || first.equals(material)) {
                firstCount++;
                return;
            }
            frequencies.clear();
            frequencies.merge(first,firstCount,Integer::sum);
            mixed = true;
        }
        frequencies.merge(material,1,Integer::sum);
    }

    public T winner(T original) {
        if (!mixed) return firstCount == 0 ? original : first;
        T winner = original;
        int maximum = frequencies.getOrDefault(original,0);
        for (Map.Entry<T,Integer> e : frequencies.entrySet()) {
            if (e.getValue() > maximum) {
                winner = e.getKey();
                maximum = e.getValue();
            }
        }
        return winner;
    }

    public int distinctMaterials() { return mixed ? frequencies.size() : (firstCount == 0 ? 0 : 1); }
}
