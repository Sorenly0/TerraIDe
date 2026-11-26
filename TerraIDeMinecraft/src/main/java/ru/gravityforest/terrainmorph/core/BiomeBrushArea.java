package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;




public final class BiomeBrushArea {
    private BiomeBrushArea() { }

    public record Span(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public int cells() { return (maxX-minX+1)/4; }
    }

    

    private static boolean shapeHits(String shape, int radius, int secondRadius,
                                     int centerX, int centerY, int centerZ,
                                     int cx, int cy, int cz, boolean axisY, boolean axisX) {
        int u=axisX?Math.clamp(centerZ,cz,cz+3)-centerZ:Math.clamp(centerX,cx,cx+3)-centerX;
        int v=axisY?Math.clamp(centerZ,cz,cz+3)-centerZ:Math.clamp(centerY,cy,cy+3)-centerY;
        int n=axisY?Math.clamp(centerY,cy,cy+3)-centerY:
                axisX?Math.clamp(centerX,cx,cx+3)-centerX:Math.clamp(centerZ,cz,cz+3)-centerZ;
        return BrushVolume.contains(shape,u,v,n,radius,secondRadius);
    }

    private static boolean overlaps(int start,int end,int a,int b) {
        return start <= b && end >= a;
    }

    public static List<Span> spans(int x, int y, int z, String face,
                                   String shape, int radius, int secondRadius, int depth,
                                   int bottomY, int topY) {
        if (radius<1 || radius>16 || secondRadius<1 || secondRadius>16
                || bottomY>topY || !BrushFootprint.valid(shape))
            throw new IllegalArgumentException("Invalid biome brush shape or bounds");
        if (!List.of("up","down","north","south","east","west").contains(face))
            throw new IllegalArgumentException("Invalid hit face");
        int planeRadiusV=BrushVolume.halfV(shape,radius,secondRadius);
        boolean axisY=face.equals("up")||face.equals("down");
        boolean axisX=face.equals("east")||face.equals("west");
        int xmin=x-radius,xmax=x+radius;
        int ymin=y-(axisY?radius:planeRadiusV),ymax=y+(axisY?radius:planeRadiusV);
        int zmin=z-(axisX?planeRadiusV:radius),zmax=z+(axisX?planeRadiusV:radius);
        if(axisY){zmin=z-planeRadiusV;zmax=z+planeRadiusV;}
        if(axisX){zmin=z-radius;zmax=z+radius;}
        ymin=Math.max(bottomY,ymin);ymax=Math.min(topY,ymax);
        if(ymin>ymax)return List.of();
        List<Span> out=new ArrayList<>();
        for(int cy=Math.floorDiv(ymin,4)*4;cy<=ymax;cy+=4) {
            for(int cz=Math.floorDiv(zmin,4)*4;cz<=zmax;cz+=4) {
                int run=Integer.MIN_VALUE,last=Integer.MIN_VALUE;
                for(int cx=Math.floorDiv(xmin,4)*4;cx<=xmax+4;cx+=4) {
                    boolean inside=cx<=xmax
                            && overlaps(cx,cx+3,xmin,xmax)
                            && overlaps(cy,cy+3,ymin,ymax)
                            && overlaps(cz,cz+3,zmin,zmax)
                            && shapeHits(shape,radius,secondRadius,x,y,z,cx,cy,cz,axisY,axisX);
                    if(inside){if(run==Integer.MIN_VALUE)run=cx;last=cx;}
                    else if(run!=Integer.MIN_VALUE){
                        out.add(new Span(run,cy,cz,last+3,cy+3,cz+3));run=Integer.MIN_VALUE;
                    }
                }
            }
        }
        return List.copyOf(out);
    }
}
