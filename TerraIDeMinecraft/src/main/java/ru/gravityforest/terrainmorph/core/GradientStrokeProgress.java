package ru.gravityforest.terrainmorph.core;

import java.util.List;

/**
 * Normalized position along a complete gradient-brush stroke. Calculated once,
 * independently of the number of normal slices per stamp.
 */
public final class GradientStrokeProgress {
    private GradientStrokeProgress() { }

    public record Point(int x,int y,int z,int face) { }

    public static double[] of(List<Point> points,int radius) {
        double[] cumulative=new double[points.size()];
        double traveled=0.0;
        double maxGap=Math.max(4.0,radius*4.0);
        for(int i=1;i<points.size();i++) {
            Point before=points.get(i-1),after=points.get(i);
            double dx=(double)after.x()-before.x();
            double dy=(double)after.y()-before.y();
            double dz=(double)after.z()-before.z();
            double segment=Math.sqrt(dx*dx+dy*dy+dz*dz);
            // A disconnected mouse jump is not a stroke segment. Do not invent
            // a long gradient interval through open air.
            if(segment<=maxGap)traveled+=segment;
            cumulative[i]=traveled;
        }
        if(traveled>0.0001) {
            for(int i=0;i<cumulative.length;i++)cumulative[i]/=traveled;
        } else if(points.size()>1) {
            for(int i=0;i<cumulative.length;i++)cumulative[i]=i/(double)(points.size()-1);
        }
        return cumulative;
    }

    /** Compensates for GradientDither's squared-distance mapping. */
    public static double influence(double progress,double radial) {
        double t=Math.clamp(progress+0.018*(1.0-Math.clamp(radial,0,1)),0.0,1.0);
        return 1.0-Math.sqrt(t);
    }
}
