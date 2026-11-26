package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;

/** One-block lattice on the near face of a cubic/rectangular brush. */
public final class BrushFaceGrid {
    private BrushFaceGrid() { }

    public static List<BrushWireframe.Segment> build(String shape, int radius, int secondaryRadius) {
        if (!("square".equals(shape) || "rectangle".equals(shape))
                || radius < 1 || secondaryRadius < 1) return List.of();
        int halfV = BrushFootprint.halfV(shape, radius, secondaryRadius);
        double xMin = -radius - 0.5;
        double xMax = radius + 0.5;
        double yMin = -halfV - 0.5;
        double yMax = halfV + 0.5;
        // Slightly outside the front face to prevent depth-fighting.
        double near = radius + 0.503;
        List<BrushWireframe.Segment> result = new ArrayList<>(2 * (radius + halfV) + 4);
        for (int x=-radius; x<radius; x++) {
            double u=x+0.5;
            result.add(segment(u,yMin,near,u,yMax,near));
        }
        for (int y=-halfV; y<halfV; y++) {
            double v=y+0.5;
            result.add(segment(xMin,v,near,xMax,v,near));
        }
        // A second face grid is deliberately omitted: it would turn the volume
        // into overlapping diagonal lines when viewed from the side.
        return List.copyOf(result);
    }

    /** A one-block grid on every face, in local brush coordinates. */
    public record Face(int axis, int sign, List<BrushWireframe.Segment> lines) { }

    public static List<Face> buildFaces(String shape, int radius, int secondaryRadius) {
        if (!("square".equals(shape) || "rectangle".equals(shape))
                || radius < 1 || secondaryRadius < 1) return List.of();
        int[] half = {radius, BrushFootprint.halfV(shape, radius, secondaryRadius), radius};
        List<Face> faces = new ArrayList<>(6);
        for (int axis=0;axis<3;axis++) {
            int a=(axis+1)%3, b=(axis+2)%3;
            for(int sign:new int[]{-1,1}) {
                double fixed = sign * (half[axis] + 0.506);
                List<BrushWireframe.Segment> lines = new ArrayList<>(2*(half[a]+half[b]));
                for(int i=-half[a];i<half[a];i++) {
                    double[] start=new double[3],end=new double[3];
                    start[axis]=end[axis]=fixed;
                    start[a]=end[a]=i+0.5;
                    start[b]=-half[b]-0.5;
                    end[b]=half[b]+0.5;
                    lines.add(segment(start[0],start[1],start[2],end[0],end[1],end[2]));
                }
                for(int i=-half[b];i<half[b];i++) {
                    double[] start=new double[3],end=new double[3];
                    start[axis]=end[axis]=fixed;
                    start[b]=end[b]=i+0.5;
                    start[a]=-half[a]-0.5;
                    end[a]=half[a]+0.5;
                    lines.add(segment(start[0],start[1],start[2],end[0],end[1],end[2]));
                }
                faces.add(new Face(axis,sign,List.copyOf(lines)));
            }
        }
        return List.copyOf(faces);
    }

    private static BrushWireframe.Segment segment(double u1,double v1,double n1,
                                                    double u2,double v2,double n2) {
        return new BrushWireframe.Segment(
                new BrushWireframe.Point(u1,v1,n1),
                new BrushWireframe.Point(u2,v2,n2));
    }
}
