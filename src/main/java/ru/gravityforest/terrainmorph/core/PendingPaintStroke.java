package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/** Server-thread intake of a single deferred stroke. Each stamp is validated
 * on arrival, against the then-current server-side camera/player position.
 * Neither a bad point nor moving the camera at release invalidates good points.
 * World changes and overflow invalidate the entire transfer, including later
 * fragments, until its final packet or explicit cancellation. */
public final class PendingPaintStroke<T,W> {
    public enum Failure { WORLD_CHANGED, LIMIT, BUSY, PERMISSION }
    private final W world;
    private final ArrayList<T> accepted = new ArrayList<>();
    private int received, rejected;
    private Failure failure;

    public PendingPaintStroke(W world) { this.world = Objects.requireNonNull(world); }

    public void invalidate(Failure reason) {
        if (failure == null) failure = Objects.requireNonNull(reason);
        accepted.clear();
    }

    public void append(W currentWorld, List<T> points, Predicate<T> valid) {
        if (failure != null) return;
        if (!world.equals(currentWorld)) { invalidate(Failure.WORLD_CHANGED); return; }
        if (points.size() > PaintStrokeTransfer.MAX_STAMPS - received) {
            invalidate(Failure.LIMIT); return;
        }
        received += points.size();
        for (T point : points) {
            if (valid.test(point)) accepted.add(point);
            else rejected++;
        }
    }

    public Failure failure() { return failure; }
    public int received() { return received; }
    public int rejected() { return rejected; }
    public List<T> accepted() { return List.copyOf(accepted); }

    /** Match the original reach guard exactly, using block centers. */
    public static boolean withinReach(int x,int y,int z,double eyeX,double eyeY,double eyeZ,double maxReach) {
        double dx=x+0.5-eyeX,dy=y+0.5-eyeY,dz=z+0.5-eyeZ;
        return dx*dx+dy*dy+dz*dz <= maxReach*maxReach;
    }
}
