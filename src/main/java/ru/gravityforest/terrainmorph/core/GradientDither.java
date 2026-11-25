package ru.gravityforest.terrainmorph.core;

import java.util.List;






public final class GradientDither {
    private GradientDither() { }

    public static int index(double influence, List<Integer> weights, int softness,
                            int worldX, int worldY, int worldZ) {
        if (weights.isEmpty()) throw new IllegalArgumentException("empty gradient");
        if (weights.size() == 1 || softness <= 0)
            return GradientWeights.index(influence, weights);
        double total = 0;
        for (int weight : weights) total += Math.max(0, weight);
        if (total == 0) return 0;
        double position = Math.pow(1.0 - Math.clamp(influence, 0.0, 1.0), 2.0);
        double boundary = 0;
        for (int i = 0; i < weights.size() - 1; i++) {
            double width = Math.max(0, weights.get(i)) / total;
            boundary += width;
            int next = i + 1;
            while (next < weights.size() && weights.get(next) <= 0) next++;
            if (width == 0 || next == weights.size()) continue;
            double nextWidth = Math.max(0, weights.get(next)) / total;
            
            
            double transitionWidth = Math.min(width, nextWidth) * Math.clamp(softness, 0, 100) / 100.0;
            if (transitionWidth > 0 && Math.abs(position - boundary) < transitionWidth * 0.5) {
                double t = Math.clamp((position - boundary) / transitionWidth + 0.5, 0.0, 1.0);
                t = t*t*(3.0-2.0*t); 
                return noise(worldX,worldY,worldZ) < t ? next : i;
            }
        }
        return GradientWeights.index(influence, weights);
    }

    /** Weighted spatial gradient: linear percentages, with transitions formed
     *  by small coherent material patches rather than per-block speckle. */
    public static int indexAtProgress(double progress,List<Integer> weights,int softness,
                                      int x,int y,int z) {
        if(weights.isEmpty())throw new IllegalArgumentException("empty gradient");
        if(weights.size()==1)return 0;
        int sum=0;
        for(int weight:weights)sum+=Math.max(0,weight);
        if(sum==0)return 0;
        double coordinate=Math.clamp(progress,0.0,1.0)*sum;
        int last=0;
        double boundary=0;
        double blend=Math.clamp(softness,0,100)/100.0;
        for(int i=0;i<weights.size();i++) {
            int width=Math.max(0,weights.get(i));
            if(width==0)continue;
            last=i;
            boundary+=width;
            int next=i+1;
            while(next<weights.size() && weights.get(next)<=0)next++;
            if(next>=weights.size())continue;
            double nextWidth=Math.max(0,weights.get(next));
            double transition=Math.min(width,nextWidth)*blend*0.8;
            if(transition>0 && Math.abs(coordinate-boundary)<transition/2.0) {
                double t=Math.clamp((coordinate-boundary)/transition+0.5,0.0,1.0);
                t=t*t*(3.0-2.0*t);
                return smoothNoise(x,y,z)<t?next:i;
            }
            if(coordinate<boundary)return i;
        }
        return last;
    }

    /** Stroke-scoped immutable transition table. Unlike indexAtProgress(), the
     *  positive weights, cumulative boundaries and next material are calculated
     *  once for an entire compatible source-block palette. */
    public static final class Prepared {
        private final int[] positiveWidths;
        private final int[] nextPositive;
        private final double[] boundaries;
        private final double[] transitions;
        private final int sum;

        private Prepared(List<Integer> weights, int softness) {
            int size = weights.size();
            if(size == 0) throw new IllegalArgumentException("empty gradient");
            positiveWidths = new int[size];
            nextPositive = new int[size];
            boundaries = new double[size];
            transitions = new double[size];
            int total = 0;
            for(int i=0;i<size;i++) {
                positiveWidths[i] = Math.max(0,weights.get(i));
                total += positiveWidths[i];
            }
            sum = total;
            double boundary = 0;
            double blend = Math.clamp(softness,0,100)/100.0;
            for(int i=0;i<size;i++) {
                int width = positiveWidths[i];
                if(width==0) {nextPositive[i]=-1;continue;}
                boundary += width;
                boundaries[i] = boundary;
                int next=i+1;
                while(next<size && positiveWidths[next]<=0)next++;
                nextPositive[i]=next<size ? next : -1;
                if(next<size) {
                    double nextWidth=positiveWidths[next];
                    transitions[i]=Math.min(width,nextWidth)*blend*0.8;
                }
            }
        }

        public int index(double progress, int x, int y, int z) {
            if(positiveWidths.length==1 || sum==0)return 0;
            double coordinate=Math.clamp(progress,0.0,1.0)*sum;
            int last=0;
            for(int i=0;i<positiveWidths.length;i++) {
                int width=positiveWidths[i];
                if(width==0)continue;
                last=i;
                int next=nextPositive[i];
                if(next<0)continue;
                double transition=transitions[i];
                double boundary=boundaries[i];
                if(transition>0 && Math.abs(coordinate-boundary)<transition/2.0) {
                    double t=Math.clamp((coordinate-boundary)/transition+0.5,0.0,1.0);
                    t=t*t*(3.0-2.0*t);
                    return smoothNoise(x,y,z)<t?next:i;
                }
                if(coordinate<boundary)return i;
            }
            return last;
        }
    }

    public static Prepared prepare(List<Integer> weights,int softness) {
        return new Prepared(weights,softness);
    }

    /** Smooth 3-D value noise, stable in world space between overlapping stamps. */
    public static double smoothNoise(int x,int y,int z) {
        int gx=Math.floorDiv(x,5),gy=Math.floorDiv(y,5),gz=Math.floorDiv(z,5);
        double fx=Math.floorMod(x,5)/5.0,fy=Math.floorMod(y,5)/5.0,fz=Math.floorMod(z,5)/5.0;
        fx=fx*fx*(3-2*fx);fy=fy*fy*(3-2*fy);fz=fz*fz*(3-2*fz);
        double bottom=lerp(lerp(noise(gx,gy,gz),noise(gx+1,gy,gz),fx),
                           lerp(noise(gx,gy,gz+1),noise(gx+1,gy,gz+1),fx),fz);
        double top=lerp(lerp(noise(gx,gy+1,gz),noise(gx+1,gy+1,gz),fx),
                        lerp(noise(gx,gy+1,gz+1),noise(gx+1,gy+1,gz+1),fx),fz);
        return 0.85*lerp(bottom,top,fy)+0.15*noise(x,y,z);
    }
    private static double lerp(double a,double b,double t) {return a+(b-a)*t;}

    public static double noise(int x, int y, int z) {
        int h = x * 0x1f123bb5 ^ y * 0x5f356495 ^ z * 0x6c8e9cf5;
        h ^= h >>> 16;
        h *= 0x7feb352d;
        h ^= h >>> 15;
        h *= 0x846ca68b;
        h ^= h >>> 16;
        return (h & 0xFFFFFFFFL) / 4294967296.0;
    }
}
