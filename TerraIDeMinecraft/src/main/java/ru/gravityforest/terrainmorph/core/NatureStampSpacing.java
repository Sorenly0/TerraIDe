package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Reduce redundant, heavily overlapping stamps for large nature brushes.
 * Both endpoints and sharp turns of a continuous stroke are preserved.
 */
public final class NatureStampSpacing {
    private NatureStampSpacing() { }

    public record Point(int x,int y,int z,int face) { }

    public static int step(int radius) {
        if(radius<8)return 1;
        return Math.max(1,Math.min(4,radius/4));
    }

    public static List<Integer> keepIndices(List<Point> points,int radius) {
        if(points.isEmpty())return List.of();
        int spacing=step(radius);
        List<Integer> kept=new ArrayList<>();
        kept.add(0);
        if(spacing==1) {
            for(int i=1;i<points.size();i++)kept.add(i);
            return List.copyOf(kept);
        }
        double traveled=0;
        for(int i=1;i<points.size();i++) {
            Point prior=points.get(i-1),next=points.get(i);
            boolean disconnected=prior.face()!=next.face() ||
                    !BrushStrokePath.connect(prior.x(),prior.y(),prior.z(),
                            next.x(),next.y(),next.z(),radius);
            if(disconnected) {
                if(kept.get(kept.size()-1)!=i-1)kept.add(i-1);
                kept.add(i);
                traveled=0;
                continue;
            }
            long dx=(long)next.x()-prior.x(),
                    dy=(long)next.y()-prior.y(),dz=(long)next.z()-prior.z();
            traveled+=Math.sqrt(dx*dx+dy*dy+dz*dz);
            boolean sharpTurn=false;
            if(i+1<points.size() && traveled>=spacing*0.5) {
                Point following=points.get(i+1);
                if(following.face()==next.face()) {
                    long bx=(long)following.x()-next.x(),
                            by=(long)following.y()-next.y(),bz=(long)following.z()-next.z();
                    double first=dx*dx+dy*dy+dz*dz;
                    double second=bx*bx+by*by+bz*bz;
                    if(first>0 && second>0)
                        sharpTurn=(dx*bx+dy*by+dz*bz)/Math.sqrt(first*second)<0.5;
                }
            }
            if(traveled>=spacing || sharpTurn) {
                kept.add(i);
                traveled=0;
            }
        }
        if(kept.get(kept.size()-1)!=points.size()-1)kept.add(points.size()-1);
        return List.copyOf(kept);
    }
}
