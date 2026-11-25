package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;


public final class GradientPalette {
    private GradientPalette() { }
    public static <T> List<T> move(List<T> original, int from, int to) {
        if (from < 0 || from >= original.size() || to < 0 || to >= original.size())
            throw new IndexOutOfBoundsException();
        List<T> copy = new ArrayList<>(original);
        T value = copy.remove(from);
        copy.add(to, value);
        return copy;
    }
    public static <T> List<T> add(List<T> original, T item, int limit) {
        if (original.size() >= limit || original.contains(item)) return List.copyOf(original);
        List<T> copy = new ArrayList<>(original);
        copy.add(item);
        return copy;
    }
}
