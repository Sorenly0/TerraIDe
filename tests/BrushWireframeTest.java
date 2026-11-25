package ru.gravityforest.terrainmorph.core;

import java.util.List;

public final class BrushWireframeTest {
    public static void main(String[] args) {
        for (String shape : List.of("circle", "oval", "square", "rectangle", "diamond")) {
            for (int radius = 1; radius <= 16; radius++) {
                List<BrushWireframe.Segment> lines=BrushWireframe.build(shape,radius,7);
                if(lines.isEmpty() || lines.size()>6000) throw new AssertionError(shape+" line count "+lines.size());
                for(BrushWireframe.Segment line : lines) {
                    if(line.a().equals(line.b())) throw new AssertionError("zero-length line");
                    if(!Double.isFinite(line.a().u()) || !Double.isFinite(line.b().v()))
                        throw new AssertionError("invalid coordinates");
                    for (double coordinate : new double[]{line.a().u(),line.a().v(),line.a().n(),
                            line.b().u(),line.b().v(),line.b().n()})
                        if (Math.abs(coordinate * 2 - Math.rint(coordinate * 2)) > 1.0e-8)
                            throw new AssertionError("non-grid-aligned vertex");
                }
                if ((shape.equals("square") || shape.equals("rectangle")) && lines.size()!=12)
                    throw new AssertionError("rectangular shell must have 12 outer edges");
            }
        }
        System.out.println("BrushWireframeTest OK");
    }
}
