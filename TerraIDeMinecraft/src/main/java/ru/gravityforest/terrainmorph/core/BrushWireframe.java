package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Exterior, grid-aligned wireframe of the exact discrete BrushVolume. */
public final class BrushWireframe {
    private BrushWireframe() { }

    public record Point(double u, double v, double n) { }
    public record Segment(Point a, Point b) { }
    private record GridPoint(int u, int v, int n) implements Comparable<GridPoint> {
        @Override public int compareTo(GridPoint other) {
            int c = Integer.compare(u, other.u);
            if (c != 0) return c;
            c = Integer.compare(v, other.v);
            return c != 0 ? c : Integer.compare(n, other.n);
        }
        Point toPoint() { return new Point(u / 2.0, v / 2.0, n / 2.0); }
    }
    private record GridEdge(GridPoint a, GridPoint b) {
        static GridEdge of(GridPoint x, GridPoint y) {
            return x.compareTo(y) <= 0 ? new GridEdge(x, y) : new GridEdge(y, x);
        }
    }

    public static List<Segment> build(String shape, int radius, int secondRadius) {
        if (!BrushFootprint.valid(shape) || radius < 1 || secondRadius < 1) return List.of();
        int halfV = BrushVolume.halfV(shape, radius, secondRadius);
        // All coordinates are stored in doubled block-space, so a block centered
        // at integer (u,v,n) has faces exactly at coordinate +/- 0.5.
        Set<GridEdge> edges = new HashSet<>();
        for (int u=-radius;u<=radius;u++)
            for (int v=-halfV;v<=halfV;v++)
                for (int n=-radius;n<=radius;n++) {
                    if (!inside(shape,u,v,n,radius,secondRadius)) continue;
                    int[] coord = {u,v,n};
                    for (int normalAxis=0;normalAxis<3;normalAxis++)
                        for (int sign : new int[]{-1,1}) {
                            int[] neighbor=coord.clone();
                            neighbor[normalAxis]+=sign;
                            if (inside(shape,neighbor[0],neighbor[1],neighbor[2],radius,secondRadius)) continue;
                            int tangentialA=(normalAxis+1)%3;
                            int tangentialB=(normalAxis+2)%3;
                            for (int tangentAxis : new int[]{tangentialA,tangentialB})
                                for (int tangentSign : new int[]{-1,1}) {
                                    int[] other=coord.clone();
                                    other[tangentAxis]+=tangentSign;
                                    int[] otherFront=other.clone();
                                    otherFront[normalAxis]+=sign;
                                    // Don't draw dividing lines between coplanar exposed faces.
                                    boolean sameFlatFace=inside(shape,other[0],other[1],other[2],radius,secondRadius)
                                            && !inside(shape,otherFront[0],otherFront[1],otherFront[2],radius,secondRadius);
                                    if (sameFlatFace) continue;
                                    int third=3-normalAxis-tangentAxis;
                                    int[] a={2*u,2*v,2*n};
                                    int[] b=a.clone();
                                    a[normalAxis]+=sign;
                                    b[normalAxis]+=sign;
                                    a[tangentAxis]+=tangentSign;
                                    b[tangentAxis]+=tangentSign;
                                    a[third]-=1;
                                    b[third]+=1;
                                    edges.add(GridEdge.of(new GridPoint(a[0],a[1],a[2]),
                                            new GridPoint(b[0],b[1],b[2])));
                                }
                        }
                }
        // Merge adjacent collinear edges. This avoids rendering hundreds of
        // separate segments on large flat cube faces and keeps the outline crisp.
        List<GridEdge> sorted = new ArrayList<>(edges);
        sorted.sort((a,b) -> {
            int c=axis(a)-axis(b);
            if (c!=0) return c;
            c=Integer.compare(fixedOne(a),fixedOne(b));
            if(c!=0)return c;
            c=Integer.compare(fixedTwo(a),fixedTwo(b));
            if(c!=0)return c;
            return Integer.compare(movingStart(a),movingStart(b));
        });
        List<GridEdge> merged = new ArrayList<>();
        for (GridEdge edge : sorted) {
            int last=merged.size()-1;
            if (last>=0 && sameLine(merged.get(last),edge)
                    && merged.get(last).b().equals(edge.a())) {
                merged.set(last,GridEdge.of(merged.get(last).a(),edge.b()));
            } else merged.add(edge);
        }
        List<Segment> result = new ArrayList<>(merged.size());
        for (GridEdge edge : merged) result.add(new Segment(edge.a().toPoint(),edge.b().toPoint()));
        return List.copyOf(result);
    }

    private static int axis(GridEdge e) {
        return e.a().u()!=e.b().u()?0:e.a().v()!=e.b().v()?1:2;
    }
    private static int fixedOne(GridEdge e) {
        return switch(axis(e)) {case 0 -> e.a().v(); case 1 -> e.a().u(); default -> e.a().u();};
    }
    private static int fixedTwo(GridEdge e) {
        return switch(axis(e)) {case 0 -> e.a().n(); case 1 -> e.a().n(); default -> e.a().v();};
    }
    private static int movingStart(GridEdge e) {
        return switch(axis(e)) {case 0 -> e.a().u(); case 1 -> e.a().v(); default -> e.a().n();};
    }
    private static boolean sameLine(GridEdge a, GridEdge b) {
        int axis=axis(a);
        if(axis!=axis(b))return false;
        return switch(axis) {
            case 0 -> a.a().v()==b.a().v() && a.a().n()==b.a().n();
            case 1 -> a.a().u()==b.a().u() && a.a().n()==b.a().n();
            default -> a.a().u()==b.a().u() && a.a().v()==b.a().v();
        };
    }

    private static boolean inside(String shape,int u,int v,int n,int radius,int secondRadius) {
        return BrushVolume.contains(shape,u,v,n,radius,secondRadius);
    }
}
