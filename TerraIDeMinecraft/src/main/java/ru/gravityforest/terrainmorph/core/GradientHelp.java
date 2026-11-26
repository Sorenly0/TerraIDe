package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;


public final class GradientHelp {
    private static final Comparator<Match> BEST_FIRST = Comparator.comparingDouble(Match::score)
            .thenComparing(Match::id);
    private GradientHelp() { }
    public record Sample(String id, int rgb, double textureVariation) { }
    public record Match(String id, int rgb, double colorDistance, double textureDistance, double score) { }

    /** Preserve a sampled, eligible source block as the first recommendation.
     * The source is intentionally independent of category filters: the eyedropper
     * is an explicit request for that exact material, unlike automatic search.
     */
    public static List<Match> rankWithPinned(int chosenRgb, double referenceVariation, int colorWeight,
                                             List<Sample> samples, Sample pinned, int maximum) {
        if(maximum<=0)return List.of();
        return new Prepared(samples).rankWithPinned(chosenRgb,referenceVariation,colorWeight,pinned,maximum);
    }

    public static int hsl(int hue, int saturation, int lightness) {
        float h = (Math.floorMod(hue,360)) / 360f;
        float s = Math.clamp(saturation / 100f, 0f, 1f);
        float l = Math.clamp(lightness / 100f, 0f, 1f);
        float q = l < .5f ? l * (1 + s) : l + s - l*s;
        float p = 2*l-q;
        int r=Math.round(hueChannel(p,q,h+1f/3f)*255);
        int g=Math.round(hueChannel(p,q,h)*255);
        int b=Math.round(hueChannel(p,q,h-1f/3f)*255);
        return (r<<16)|(g<<8)|b;
    }
    private static float hueChannel(float p,float q,float t) {
        if(t<0)t+=1;if(t>1)t-=1;
        if(t<1f/6f)return p+(q-p)*6*t;
        if(t<.5f)return q;
        if(t<2f/3f)return p+(q-p)*(2f/3f-t)*6;
        return p;
    }
    
    public static List<Match> rank(int chosenRgb,double referenceVariation,int colorWeight,
                                   List<Sample> samples,int maximum) {
        if(maximum<=0||samples.isEmpty())return List.of();
        return new Prepared(samples).rank(chosenRgb,referenceVariation,colorWeight,maximum);
    }

    /** Immutable palette features; reuse across cursor changes. The top-K heap
     * allocates Match records only when a candidate actually enters the heap. */
    public static final class Prepared {
        private final List<Sample> samples;
        private final ColorScience.Lab[] labs;
        private final double[] variation;
        public Prepared(List<Sample> samples){
            this.samples=List.copyOf(samples);
            labs=new ColorScience.Lab[samples.size()];variation=new double[samples.size()];
            for(int i=0;i<labs.length;i++){
                Sample sample=this.samples.get(i);
                labs[i]=ColorScience.toLab(sample.rgb());
                variation[i]=Math.clamp(sample.textureVariation(),0,1);
            }
        }
        public List<Match> rank(int rgb,double referenceVariation,int colorWeight,int maximum){
            if(maximum<=0||samples.isEmpty())return List.of();
            int count=Math.min(maximum,samples.size()),cw=Math.clamp(colorWeight,0,100);
            double weight=cw/100.0;
            var aim=ColorScience.toLab(rgb);
            PriorityQueue<Match> best=new PriorityQueue<>(count,BEST_FIRST.reversed());
            for(int i=0;i<labs.length;i++){
                double cd=ColorScience.distance(aim,labs[i]),td=Math.abs(referenceVariation-variation[i]);
                double score=weight*Math.min(1,cd/0.45)+(1-weight)*td;
                Sample sample=samples.get(i);
                Match worst=best.peek();
                if(best.size()==count){
                    int cmp=Double.compare(score,worst.score());
                    if(cmp>0||(cmp==0&&sample.id().compareTo(worst.id())>=0))continue;
                    best.remove();
                }
                best.add(new Match(sample.id(),sample.rgb(),cd,td,score));
            }
            var results=new ArrayList<>(best);results.sort(BEST_FIRST);return List.copyOf(results);
        }
        public List<Match> rankWithPinned(int rgb,double referenceVariation,int colorWeight,Sample pinned,int maximum){
            if(pinned==null)return rank(rgb,referenceVariation,colorWeight,maximum);
            if(maximum<=0)return List.of();
            double weight=Math.clamp(colorWeight,0,100)/100.0;
            double cd=ColorScience.distance(rgb,pinned.rgb()),td=Math.abs(referenceVariation-Math.clamp(pinned.textureVariation(),0,1));
            var result=new ArrayList<Match>();
            result.add(new Match(pinned.id(),pinned.rgb(),cd,td,weight*Math.min(1,cd/0.45)+(1-weight)*td));
            for(Match match:rank(rgb,referenceVariation,colorWeight,maximum)){
                if(result.size()>=maximum)break;
                if(!match.id().equals(pinned.id()))result.add(match);
            }
            return List.copyOf(result);
        }
    }
}
