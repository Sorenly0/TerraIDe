package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Greedy surface meshing for a swept selection: adjacent unit faces on the
 * same plane become one rectangle. Coordinates are world block boundaries.
 * This is a visual mesh and never changes the authoritative painted blocks.
 */
public final class BrushGhostMesh {
    private BrushGhostMesh() { }

    // Side: down, up, north, south, west, east (same as BrushSweptVolume).
    public record UnitFace(int x, int y, int z, int side) { }
    public record Rect(int side, int plane, int u, int v, int width, int height) { }
    private record Plane(int side, int value) { }

    private static long key(int u, int v) {
        return ((long)u << 32) | (v & 0xffffffffL);
    }
    private static int u(long key) { return (int)(key >> 32); }
    private static int v(long key) { return (int)key; }

    public static List<Rect> merge(Iterable<UnitFace> faces) {
        Map<Plane, Set<Long>> planes = new HashMap<>();
        for (UnitFace f : faces) {
            if (f.side() < 0 || f.side() > 5) continue;
            int plane;
            int u;
            int v;
            switch (f.side()) {
                case 0 -> { plane = f.y(); u = f.x(); v = f.z(); }
                case 1 -> { plane = f.y() + 1; u = f.x(); v = f.z(); }
                case 2 -> { plane = f.z(); u = f.x(); v = f.y(); }
                case 3 -> { plane = f.z() + 1; u = f.x(); v = f.y(); }
                case 4 -> { plane = f.x(); u = f.z(); v = f.y(); }
                default -> { plane = f.x() + 1; u = f.z(); v = f.y(); }
            }
            planes.computeIfAbsent(new Plane(f.side(), plane), ignored -> new HashSet<>()).add(key(u,v));
        }
        ArrayList<Rect> rectangles = new ArrayList<>();
        for (Map.Entry<Plane, Set<Long>> entry : planes.entrySet()) {
            Set<Long> remaining = entry.getValue();
            ArrayList<Long> ordered = new ArrayList<>(remaining);
            ordered.sort(Comparator.comparingInt(BrushGhostMesh::v).thenComparingInt(BrushGhostMesh::u));
            for (long cell : ordered) {
                if (!remaining.contains(cell)) continue;
                int x = u(cell);
                int y = v(cell);
                int width = 1;
                while (remaining.contains(key(x + width,y))) width++;
                int height = 1;
                scan: while (true) {
                    for (int dx=0;dx<width;dx++)
                        if (!remaining.contains(key(x+dx,y+height))) break scan;
                    height++;
                }
                for (int dy=0;dy<height;dy++)
                    for (int dx=0;dx<width;dx++) remaining.remove(key(x+dx,y+dy));
                rectangles.add(new Rect(entry.getKey().side(),entry.getKey().value(),x,y,width,height));
            }
        }
        return List.copyOf(rectangles);
    }
}
