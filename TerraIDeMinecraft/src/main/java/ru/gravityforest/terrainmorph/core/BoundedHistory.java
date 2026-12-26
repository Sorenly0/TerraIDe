package ru.gravityforest.terrainmorph.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;





public final class BoundedHistory<T> {
    private record Entry<T>(T value, int cost) { }
    private final Deque<Entry<T>> undo = new ArrayDeque<>();
    private final Deque<Entry<T>> redo = new ArrayDeque<>();
    private final int maxActions;
    private final int maxWeight;
    private int currentWeight;
    private int replayLimit;

    public BoundedHistory(int maxActions, int maxWeight) {
        if (maxActions < 1 || maxWeight < 1) throw new IllegalArgumentException("positive limits required");
        this.maxActions = maxActions;
        this.maxWeight = maxWeight;
    }

    
    public void add(T value, int weight) {
        clearRedo();
        replayLimit = 0;
        put(undo, value, weight);
    }

    
    public void pushRedo(T value, int weight) {
        put(redo, value, weight);
    }

    
    public void pushUndo(T value, int weight) {
        put(undo, value, weight);
    }

    private void put(Deque<Entry<T>> target, T value, int weight) {
        Objects.requireNonNull(value);
        if (weight <= 0) throw new IllegalArgumentException("weight must be positive");
        target.addLast(new Entry<>(value, weight));
        currentWeight += weight;
        trim();
    }

    private void trim() {
        while (undo.size() + redo.size() > maxActions
                || (undo.size() + redo.size() > 1 && currentWeight > Math.max(maxWeight,replayLimit))) {
            // Both stacks replay from the tail. On a split at the action
            // limit, evict the farthest entry, never the next replay step.
            if (undo.size() >= redo.size()) currentWeight -= undo.removeFirst().cost();
            else currentWeight -= redo.removeFirst().cost();
        }
    }

    private void clearRedo() {
        while (!redo.isEmpty()) currentWeight -= redo.removeLast().cost();
    }

    public void invalidateRedo() { clearRedo(); }
    
    public void clear() { undo.clear(); redo.clear(); currentWeight = replayLimit = 0; }

    public T peek() { return undo.isEmpty() ? null : undo.getLast().value(); }
    public T peekRedo() { return redo.isEmpty() ? null : redo.getLast().value(); }
    public T pop() { return take(undo); }
    public T popRedo() { return take(redo); }

    private T take(Deque<Entry<T>> target) {
        if (target.isEmpty()) return null;
        // A single oversized stroke is allowed. During replay it may split
        // between undo and redo, but must never exceed its pre-replay cost.
        replayLimit = currentWeight;
        Entry<T> last = target.removeLast();
        currentWeight -= last.cost();
        return last.value();
    }

    public int size() { return undo.size(); }
    public int redoSize() { return redo.size(); }
    public int blockCount() { return currentWeight; }
}
