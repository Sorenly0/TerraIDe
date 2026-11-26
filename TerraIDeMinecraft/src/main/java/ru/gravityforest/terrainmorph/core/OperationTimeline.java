package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;




public final class OperationTimeline {
    public record Action(String abbreviation, int changedBlocks, String detail) { }
    private final int capacity;
    private final ArrayList<Action> actions = new ArrayList<>();
    private int current = -1;

    public OperationTimeline(int capacity) {
        if(capacity < 1) throw new IllegalArgumentException("capacity");
        this.capacity = capacity;
    }
    public void add(String abbreviation,int changedBlocks,String detail) {
        if(changedBlocks < 1)return;
        while(actions.size() > current + 1)actions.remove(actions.size()-1);
        actions.add(new Action(abbreviation,changedBlocks,detail));
        current = actions.size()-1;
        if(actions.size() > capacity) {actions.remove(0);current--;}
    }
    public void undo() {if(current >= 0)current--;}
    public void redo() {if(current+1<actions.size())current++;}
    public void clear() {actions.clear();current=-1;}
    public int currentIndex(){return current;}
    public int size(){return actions.size();}
    public List<Action> actions(){return List.copyOf(actions);}
    public Action get(int index){return actions.get(index);}
    public boolean isApplied(int index){return index<=current;}
}
