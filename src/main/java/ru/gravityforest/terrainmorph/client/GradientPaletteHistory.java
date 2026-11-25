package ru.gravityforest.terrainmorph.client;

import java.util.ArrayDeque;
import java.util.List;

public final class GradientPaletteHistory {
    private record Snapshot(List<String> stops, List<Integer> weights, String category) { }

    private final ArrayDeque<Snapshot> undo = new ArrayDeque<>();
    private final ArrayDeque<Snapshot> redo = new ArrayDeque<>();
    private final int capacity;

    public GradientPaletteHistory(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be positive");
        this.capacity = capacity;
    }

    public void remember(List<String> stops, List<Integer> weights, String category) {
        push(undo, snapshot(stops, weights, category));
        redo.clear();
    }

    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }

    public String undo(List<String> stops, List<Integer> weights, String category) {
        return restore(undo, redo, stops, weights, category);
    }

    public String redo(List<String> stops, List<Integer> weights, String category) {
        return restore(redo, undo, stops, weights, category);
    }

    private String restore(ArrayDeque<Snapshot> from, ArrayDeque<Snapshot> to,
                           List<String> stops, List<Integer> weights, String category) {
        if (from.isEmpty()) return null;
        push(to, snapshot(stops, weights, category));
        Snapshot selected = from.removeFirst();
        stops.clear();
        stops.addAll(selected.stops());
        weights.clear();
        weights.addAll(selected.weights());
        return selected.category();
    }

    private static Snapshot snapshot(List<String> stops, List<Integer> weights, String category) {
        return new Snapshot(List.copyOf(stops), List.copyOf(weights), category);
    }

    private void push(ArrayDeque<Snapshot> destination, Snapshot snapshot) {
        if (destination.size() == capacity) destination.removeLast();
        destination.addFirst(snapshot);
    }
}
