package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;

/** Exterior, grid-aligned wireframe of the exact discrete BrushVolume. */
public final class BrushWireframe {
    private BrushWireframe() { }

    public record Point(double u, double v, double n) { }
    public record Segment(Point a, Point b) { }

    public static List<Segment> build(String shape, int radius, int secondRadius) {
        if (!BrushFootprint.valid(shape) || radius < 1 || secondRadius < 1) return List.of();
        int halfV = BrushVolume.halfV(shape, radius, secondRadius);
        boolean box = "square".equals(shape) || "rectangle".equals(shape);
        List<Segment> edges = new ArrayList<>(box ? 12 : 128);
        for (int axis = 0; axis < 3; axis++) {
            int length = axis == 1 ? halfV : radius;
            int first = axis == 0 ? halfV : radius;
            int second = axis == 2 ? halfV : radius;
            if (box) {
                for (int a : new int[]{-first, first + 1})
                    for (int b : new int[]{-second, second + 1})
                        emit(edges, axis, a, b, -length, length + 1);
                continue;
            }
            // Every supported shape is symmetric and convex along each grid
            // line. Store just the last occupied coordinate for one octant.
            int[][] extent = new int[first + 2][second + 2];
            for (int a = 0; a <= first + 1; a++) {
                int end = length;
                for (int b = 0; b <= second + 1; b++) {
                    while (end >= 0 && !BrushVolume.contains(shape,
                            axis == 0 ? end : a, axis == 0 ? a : axis == 1 ? end : b,
                            axis == 2 ? end : b, radius, secondRadius)) end--;
                    extent[a][b] = end;
                }
            }
            // Four voxels meet at a unit edge. It is an exterior crease iff
            // occupancy changes across BOTH fixed axes. Emit maximal runs in
            // traversal order without hashing, sorting or merging unit edges.
            for (int a = -first; a <= first + 1; a++) {
                int[] left = extent[Math.abs(a - 1)], right = extent[Math.abs(a)];
                for (int b = -second; b <= second + 1; b++) {
                    int low = Math.abs(b - 1), high = Math.abs(b);
                    int p = left[low], q = left[high], r = right[low], s = right[high];
                    if ((p == q && r == s) || (p == r && q == s)) continue;
                    int start = -length;
                    boolean active = false;
                    for (int i = -length; i <= length; i++) {
                        int d = Math.abs(i);
                        boolean x = d <= p, y = d <= q, z = d <= r, w = d <= s;
                        boolean edge = (x != y || z != w) && (x != z || y != w);
                        if (edge && !active) start = i;
                        if (!edge && active) emit(edges, axis, a, b, start, i);
                        active = edge;
                    }
                    if (active) emit(edges, axis, a, b, start, length + 1);
                }
            }
        }
        return List.copyOf(edges);
    }

    private static void emit(List<Segment> out, int axis, int a, int b, int start, int end) {
        out.add(new Segment(point(axis, a - 0.5, b - 0.5, start - 0.5),
                            point(axis, a - 0.5, b - 0.5, end - 0.5)));
    }

    private static Point point(int axis, double a, double b, double value) {
        return switch (axis) {
            case 0 -> new Point(value, a, b);
            case 1 -> new Point(a, value, b);
            default -> new Point(a, b, value);
        };
    }
}
