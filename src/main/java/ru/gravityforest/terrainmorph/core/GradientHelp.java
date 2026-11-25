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
        if (pinned == null) return rank(chosenRgb, referenceVariation, colorWeight, samples, maximum);
        if (maximum <= 0) return List.of();
        int cw = Math.clamp(colorWeight, 0, 100);
        double colorDistance = ColorScience.distance(chosenRgb, pinned.rgb());
        double textureDistance = Math.abs(referenceVariation - Math.clamp(pinned.textureVariation(), 0, 1));
        double score = (cw / 100.0) * Math.min(1, colorDistance / 0.45)
                + (1 - cw / 100.0) * textureDistance;
        List<Match> results = new ArrayList<>();
        results.add(new Match(pinned.id(), pinned.rgb(), colorDistance, textureDistance, score));
        for (Match match : rank(chosenRgb, referenceVariation, colorWeight, samples, maximum)) {
            if (results.size() >= maximum) break;
            if (!match.id().equals(pinned.id())) results.add(match);
        }
        return List.copyOf(results);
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
        if(maximum<=0 || samples.isEmpty())return List.of();
        int cw=Math.clamp(colorWeight,0,100);
        int count=Math.min(maximum,samples.size());
        // Highest-scoring match at the head; replacing it costs O(log count).
        // With the eight-card HSV panel, this avoids sorting every eligible block.
        PriorityQueue<Match> best=new PriorityQueue<>(count,BEST_FIRST.reversed());
        for(Sample entry:samples) {
            double cd=ColorScience.distance(chosenRgb,entry.rgb());
            double td=Math.abs(referenceVariation-Math.clamp(entry.textureVariation(),0,1));
            double score=(cw/100.0)*Math.min(1,cd/0.45)+(1-cw/100.0)*td;
            Match candidate=new Match(entry.id(),entry.rgb(),cd,td,score);
            if(best.size()<count)best.add(candidate);
            else if(BEST_FIRST.compare(candidate,best.peek())<0) {
                best.remove();
                best.add(candidate);
            }
        }
        List<Match> results=new ArrayList<>(best);
        results.sort(BEST_FIRST);
        return List.copyOf(results);
    }
}
