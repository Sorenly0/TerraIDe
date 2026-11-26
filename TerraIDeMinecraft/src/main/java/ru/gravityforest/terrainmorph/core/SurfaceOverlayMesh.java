package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;









public final class SurfaceOverlayMesh {
    private SurfaceOverlayMesh() { }

    public record Cell(int u, int v, int plane) { }
    public record Rectangle(int u, int v, int width, int height, int plane) { }

    
    public record Edge(boolean alongU, int fixed, int from, int length, int plane) { }

    public record Mesh(List<Rectangle> fill, List<Edge> outline) { }

    private static long key(int u, int v) {
        return ((long) u << 32) | (v & 0xffffffffL);
    }

    public static Mesh build(List<Cell> cells) {
        if (cells.isEmpty()) return new Mesh(List.of(), List.of());
        Map<Long, Cell> occupied = new HashMap<>(cells.size() * 2);
        for (Cell c : cells) occupied.put(key(c.u(), c.v()), c);

        
        
        List<Cell> ordered = new ArrayList<>(occupied.values());
        ordered.sort(Comparator.comparingInt(Cell::v).thenComparingInt(Cell::u));
        Set<Long> covered = new HashSet<>(cells.size() * 2);
        List<Rectangle> fill = new ArrayList<>();
        for (Cell cell : ordered) {
            if (covered.contains(key(cell.u(), cell.v()))) continue;
            int width = 0;
            while (samePlane(occupied, covered, cell.u() + width, cell.v(), cell.plane())) width++;
            int height = 1;
            row: while (true) {
                for (int dx = 0; dx < width; dx++) {
                    if (!samePlane(occupied, covered, cell.u() + dx, cell.v() + height, cell.plane())) break row;
                }
                height++;
            }
            for (int dy = 0; dy < height; dy++) {
                for (int dx = 0; dx < width; dx++) covered.add(key(cell.u() + dx, cell.v() + dy));
            }
            fill.add(new Rectangle(cell.u(), cell.v(), width, height, cell.plane()));
        }

        
        
        List<Edge> pieces = new ArrayList<>();
        for (Cell cell : occupied.values()) {
            int u = cell.u(), v = cell.v(), plane = cell.plane();
            if (!occupied.containsKey(key(u, v - 1))) pieces.add(new Edge(true, v, u, 1, plane));
            if (!occupied.containsKey(key(u, v + 1))) pieces.add(new Edge(true, v + 1, u, 1, plane));
            if (!occupied.containsKey(key(u - 1, v))) pieces.add(new Edge(false, u, v, 1, plane));
            if (!occupied.containsKey(key(u + 1, v))) pieces.add(new Edge(false, u + 1, v, 1, plane));
        }
        pieces.sort(Comparator.comparing(Edge::alongU)
                .thenComparingInt(Edge::plane)
                .thenComparingInt(Edge::fixed)
                .thenComparingInt(Edge::from));
        List<Edge> outline = new ArrayList<>();
        for (Edge piece : pieces) {
            int index = outline.size() - 1;
            if (index >= 0) {
                Edge last = outline.get(index);
                if (last.alongU() == piece.alongU()
                        && last.plane() == piece.plane()
                        && last.fixed() == piece.fixed()
                        && last.from() + last.length() == piece.from()) {
                    outline.set(index, new Edge(last.alongU(), last.fixed(), last.from(),
                            last.length() + piece.length(), last.plane()));
                    continue;
                }
            }
            outline.add(piece);
        }
        return new Mesh(List.copyOf(fill), List.copyOf(outline));
    }

    private static boolean samePlane(Map<Long, Cell> occupied, Set<Long> covered, int u, int v, int plane) {
        long key = key(u, v);
        Cell c = occupied.get(key);
        return c != null && c.plane() == plane && !covered.contains(key);
    }
}
