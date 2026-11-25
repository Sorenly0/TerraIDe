package ru.gravityforest.terrainmorph.core;
import java.util.ArrayDeque;
import java.util.Objects;
/** Bounded FIFO; requests never run while an earlier edit is active. */
public final class HistoryRequestQueue<W> {
    private record Request<W>(W world,HistoryAction action){}
    private final ArrayDeque<Request<W>> requests=new ArrayDeque<>();
    private final int capacity;
    public HistoryRequestQueue(int capacity){if(capacity<1)throw new IllegalArgumentException("capacity");this.capacity=capacity;}
    public boolean offer(W world,HistoryAction action){
        Objects.requireNonNull(world);Objects.requireNonNull(action);
        if(requests.size()>=capacity)return false;
        requests.addLast(new Request<>(world,action));return true;
    }
    public HistoryAction pollReady(W world,boolean busy){
        if(busy)return null;
        while(!requests.isEmpty()){
            var request=requests.removeFirst();
            if(request.world().equals(world))return request.action();
        }
        return null;
    }
    public int size(){return requests.size();}
    public boolean isEmpty(){return requests.isEmpty();}
    public void clear(){requests.clear();}
}
