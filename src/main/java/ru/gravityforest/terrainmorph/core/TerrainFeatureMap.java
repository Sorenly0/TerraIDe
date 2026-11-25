package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;







public final class TerrainFeatureMap {
    private TerrainFeatureMap() { }

    @FunctionalInterface public interface Heights { Integer at(int x, int z); }
    public enum Position { RIDGE, UPPER_SLOPE, OPEN_SLOPE, FOOT_SLOPE, VALLEY, CLIFF, UNKNOWN }

    public record Features(double tpiLocal, double tpiRegional, double convergence,
                           double slopeDegrees, double flowAccumulation,
                           double wetnessPotential, double sourceCliff,
                           double confidence, Position position) {
        public static Features unknown() {
            return new Features(0, 0, 0, 0, 0, 0, 0, 0, Position.UNKNOWN);
        }
    }

    private static final int[][] NEIGHBORS = {{-1,-1},{0,-1},{1,-1},{-1,0},{1,0},{-1,1},{0,1},{1,1}};

    public static Features compute(Heights heights, int x, int z) {
        Integer center = heights.at(x,z);
        if (center == null) return Features.unknown();
        Average local = ring(heights,x,z,center,4);
        Average regional = ring(heights,x,z,center,24);
        Average wide = ring(heights,x,z,center,48);
        if (local.count < 4 || regional.count < 4) return Features.unknown();
        double tpiLocal = clamp((center-local.mean)/8.0, -1, 1);
        double tpiRegional = clamp((center-(regional.mean*0.72+wide.mean*0.28))/26.0, -1, 1);
        Integer east = heights.at(x+2,z),west = heights.at(x-2,z);
        Integer north = heights.at(x,z-2),south = heights.at(x,z+2);
        double dx = derivative(center,east,west,4.0), dz = derivative(center,south,north,4.0);
        double slope = Math.toDegrees(Math.atan(Math.hypot(dx,dz)));
        
        double convergence = clamp((local.mean-center)/6.0,-1,1);
        double cliff = clamp(Math.max(regional.maximum-center,center-regional.minimum)/22.0,0,1);
        Drainage drainage = drainage(heights,x,z,3);
        double drainageContribution = Math.log1p(drainage.accumulation)/Math.log(82.0);
        double wetness = clamp(0.48*drainageContribution
                +0.33*Math.max(0,convergence)+0.19*Math.max(0,-tpiRegional)
                -0.14*clamp(slope/50.0,0,1), 0,1);
        double confidence = clamp((local.count+regional.count+wide.count)/24.0,0,1)
                * drainage.coverage;
        Position position;
        if (confidence < 0.45) position=Position.UNKNOWN;
        else if(slope>62 && cliff>0.45)position=Position.CLIFF;
        else if(tpiRegional>0.25 && tpiLocal>0.06)position=Position.RIDGE;
        else if(tpiRegional>0.11)position=Position.UPPER_SLOPE;
        else if(tpiRegional< -0.22 && convergence>0.04)position=Position.VALLEY;
        else if(tpiRegional< -0.08 && slope>5)position=Position.FOOT_SLOPE;
        else position=Position.OPEN_SLOPE;
        return new Features(tpiLocal,tpiRegional,convergence,slope,drainage.accumulation,
                wetness,cliff,confidence,position);
    }

    private record Average(double mean,int count,int minimum,int maximum) { }
    private static Average ring(Heights h,int x,int z,int fallback,int radius) {
        double sum=0;int count=0,minimum=Integer.MAX_VALUE,maximum=Integer.MIN_VALUE;
        for(int[] n:NEIGHBORS) {
            Integer v=h.at(x+n[0]*radius,z+n[1]*radius);
            if(v==null)continue;
            sum+=v;count++;minimum=Math.min(minimum,v);maximum=Math.max(maximum,v);
        }
        return count==0?new Average(fallback,0,fallback,fallback)
                :new Average(sum/count,count,minimum,maximum);
    }
    private static double derivative(int fallback,Integer plus,Integer minus,double width) {
        if(plus!=null && minus!=null)return (plus-minus)/width;
        if(plus!=null)return (plus-fallback)/(width/2);
        if(minus!=null)return (fallback-minus)/(width/2);
        return 0;
    }

    private record Drainage(double accumulation,double coverage) { }
    




    private static Drainage drainage(Heights h,int x,int z,int step) {
        final int size=9, count=size*size,mid=4;
        int[] heights=new int[count],recipient=new int[count];
        boolean[] valid=new boolean[count];
        double[] area=new double[count];
        int present=0;
        for(int r=0;r<size;r++)for(int c=0;c<size;c++) {
            int i=r*size+c;
            Integer elevation=h.at(x+(c-mid)*step,z+(r-mid)*step);
            if(elevation==null){recipient[i]=-1;continue;}
            heights[i]=elevation;valid[i]=true;area[i]=1;present++;
        }
        if(!valid[mid*size+mid])return new Drainage(0,0);
        for(int r=0;r<size;r++)for(int c=0;c<size;c++) {
            int i=r*size+c;
            recipient[i]=-1;
            if(!valid[i])continue;
            double best=0;
            for(int[] n:NEIGHBORS) {
                int col=c+n[0],row=r+n[1];
                if(col<0||row<0||col>=size||row>=size)continue;
                int j=row*size+col;
                if(!valid[j])continue;
                double drop=(heights[i]-heights[j])/Math.hypot(n[0],n[1]);
                if(drop>best) {best=drop;recipient[i]=j;}
            }
        }
        List<Integer> ordered=new ArrayList<>();
        for(int i=0;i<count;i++)if(valid[i])ordered.add(i);
        ordered.sort(Comparator.comparingInt((Integer i)->heights[i]).reversed());
        for(int i:ordered)if(recipient[i]>=0)area[recipient[i]]+=area[i];
        
        return new Drainage(Math.min(80,Math.max(0,area[mid*size+mid]-1)),present/(double)count);
    }
    private static double clamp(double value,double min,double max){return Math.max(min,Math.min(max,value));}
}
