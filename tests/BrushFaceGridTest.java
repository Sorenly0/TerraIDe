package ru.gravityforest.terrainmorph.core;

import java.util.List;

public final class BrushFaceGridTest {
    public static void main(String[] args) {
        int checks=0;
        for(String shape : new String[]{"square","rectangle"}) {
            for(int radius=1;radius<=16;radius++)for(int second=1;second<=16;second++) {
                int halfV=BrushFootprint.halfV(shape,radius,second);
                List<BrushWireframe.Segment> edges=BrushFaceGrid.build(shape,radius,second);
                if(edges.size()!=2*radius+2*halfV)
                    throw new AssertionError("Grid count does not match block separators: "+shape+" "+radius+" "+second);
                for(BrushWireframe.Segment e : edges) {
                    BrushWireframe.Point a=e.a(), b=e.b();
                    if(Math.abs(a.n()-(radius+0.503))>1e-9 || Math.abs(b.n()-(radius+0.503))>1e-9)
                        throw new AssertionError("Grid plane is not block-aligned");
                    boolean alongU=a.v()==b.v() && a.u()!=b.u();
                    boolean alongV=a.u()==b.u() && a.v()!=b.v();
                    if(!alongU && !alongV)throw new AssertionError("Diagonal grid edge");
                    if(alongU && (a.v()!=Math.rint(a.v()-0.5)+0.5))throw new AssertionError("Wrong Y divider");
                    if(alongV && (a.u()!=Math.rint(a.u()-0.5)+0.5))throw new AssertionError("Wrong X divider");
                    checks++;
                }
            }
        }
        if(!BrushFaceGrid.build("oval",8,8).isEmpty() || !BrushFaceGrid.build("diamond",8,8).isEmpty())
            throw new AssertionError("Grid should only apply to box shapes");
        System.out.println("PASS: "+checks+" block grid segments, two shapes and radii 1..16");
    }
}
