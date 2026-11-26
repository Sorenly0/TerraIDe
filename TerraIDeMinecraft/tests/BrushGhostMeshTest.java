package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class BrushGhostMeshTest {
    public static void main(String[] args) {
        // Unit-face coverage remains exact after greedy merging, including
        // disconnected faces, negative coordinates, corners and six normals.
        for (int side=0;side<6;side++) {
            List<BrushGhostMesh.UnitFace> faces = new ArrayList<>();
            for(int u=-8;u<13;u++) for(int v=-5;v<7;v++) {
                if ((u+v)%9==0)continue;
                faces.add(faceFromPlane(side,-3,u,v));
            }
            List<BrushGhostMesh.Rect> rectangles=BrushGhostMesh.merge(faces);
            Set<String> actual=new HashSet<>();
            for (BrushGhostMesh.Rect r:rectangles) {
                if(r.side()!=side||r.plane()!=-3||r.width()<1||r.height()<1)
                    throw new AssertionError("Invalid rectangle: "+r);
                for(int du=0;du<r.width();du++)for(int dv=0;dv<r.height();dv++) {
                    String key=(r.u()+du)+":"+(r.v()+dv);
                    if(!actual.add(key))throw new AssertionError("Overlapping merged rectangles: "+key);
                }
            }
            Set<String> expected=new HashSet<>();
            for(int u=-8;u<13;u++)for(int v=-5;v<7;v++)
                if((u+v)%9!=0)expected.add(u+":"+v);
            if(!actual.equals(expected))throw new AssertionError("Lost unit face, side "+side);
        }
        List<BrushGhostMesh.UnitFace> flat=new ArrayList<>();
        for(int x=0;x<80;x++)for(int z=0;z<30;z++)flat.add(new BrushGhostMesh.UnitFace(x,7,z,1));
        List<BrushGhostMesh.Rect> merged=BrushGhostMesh.merge(flat);
        if(merged.size()!=1||merged.getFirst().width()!=80||merged.getFirst().height()!=30)
            throw new AssertionError("Flat area not merged: "+merged);
        System.out.println("PASS: accurate merged ghost rectangles, six sides and 2400 faces -> one quad");
    }
    private static BrushGhostMesh.UnitFace faceFromPlane(int side,int plane,int u,int v) {
        return switch(side) {
            case 0 -> new BrushGhostMesh.UnitFace(u,plane,v,side);
            case 1 -> new BrushGhostMesh.UnitFace(u,plane-1,v,side);
            case 2 -> new BrushGhostMesh.UnitFace(u,v,plane,side);
            case 3 -> new BrushGhostMesh.UnitFace(u,v,plane-1,side);
            case 4 -> new BrushGhostMesh.UnitFace(plane,v,u,side);
            default -> new BrushGhostMesh.UnitFace(plane-1,v,u,side);
        };
    }
}
