package ru.gravityforest.terrainmorph.core;

/** Immutable ordered palette features. Safe to share across pure computations. */
public final class PreparedColorSteps {
    private final ColorScience.Lab[] labs;
    private final double[] chromas,hues,warmths;
    private final int[] colors;
    public PreparedColorSteps(int[] palette){
        colors=palette.clone();
        labs=new ColorScience.Lab[colors.length];
        chromas=new double[colors.length];hues=new double[colors.length];warmths=new double[colors.length];
        for(int i=0;i<colors.length;i++){
            var lab=ColorScience.toLab(colors[i]);labs[i]=lab;
            chromas[i]=lab.chroma();hues[i]=lab.hue();warmths[i]=warmth(lab);
        }
    }
    private static double warmth(ColorScience.Lab lab){return lab.a()*0.52+lab.b()*0.85;}
    public int tonal(int rgb,boolean darken){
        if(colors.length==0)return -1;
        var current=ColorScience.toLab(rgb);
        double bestScore=Double.POSITIVE_INFINITY;int best=-1;
        for(int i=0;i<labs.length;i++){
            var candidate=labs[i];double diff=candidate.l()-current.l();
            if(darken?diff>=-0.012:diff<=0.012)continue;
            if(Math.abs(diff)>0.105)continue;
            double chromaDifference=Math.hypot(candidate.a()-current.a(),candidate.b()-current.b());
            double score=Math.abs(Math.abs(diff)-0.038)+0.72*chromaDifference;
            if(score<bestScore){bestScore=score;best=i;}
        }
        return best;
    }
    public int chroma(int rgb,boolean increase){
        var start=ColorScience.toLab(rgb);double initial=start.chroma(),hue=start.hue();
        double best=Double.POSITIVE_INFINITY;int chosen=-1;
        for(int i=0;i<labs.length;i++){
            double step=(chromas[i]-initial)*(increase?1:-1);
            if(step<0.006)continue;
            double lightness=Math.abs(labs[i].l()-start.l());
            if(lightness>0.20)continue;
            double huePenalty=0;
            if(initial>0.015&&chromas[i]>0.015){
                double difference=hues[i]-hue;
                double delta=Math.atan2(Math.sin(difference),Math.cos(difference));
                if(Math.abs(delta)>Math.toRadians(40))continue;
                huePenalty=Math.abs(delta)/Math.PI;
            }
            double score=step+lightness*0.20+huePenalty*0.12;
            if(score<best){best=score;chosen=i;}
        }
        return chosen;
    }
    public int chromaSteps(int rgb,boolean increase,int steps){
        int index=-1,color=rgb;
        for(int step=0;step<Math.clamp(steps,1,4);step++){
            int next=chroma(color,increase);
            if(next<0)break;
            index=next;color=colors[index];
        }
        return index;
    }
    public int temperature(int rgb,boolean warmer,int strength,boolean preserveLight){
        if(strength<=0||colors.length==0)return -1;
        var base=ColorScience.toLab(rgb);
        double baseline=warmth(base),baseChroma=base.chroma(),direction=warmer?1:-1;
        double goal=Math.max(0,Math.min(100,strength))*0.00125;
        int bestIndex=-1;double bestScore=Double.POSITIVE_INFINITY;
        for(int i=0;i<labs.length;i++){
            double advance=(warmths[i]-baseline)*direction;
            if(advance<0.0025||advance>goal*2.5+0.005)continue;
            double lightnessDiff=Math.abs(labs[i].l()-base.l());
            double chromaDiff=Math.abs(chromas[i]-baseChroma);
            if(lightnessDiff>(preserveLight?0.15:0.30))continue;
            double score=Math.abs(advance-goal)*1.30+lightnessDiff*(preserveLight?1.30:0.28)+chromaDiff*0.18;
            if(score<bestScore){bestScore=score;bestIndex=i;}
        }
        return bestIndex;
    }

    /** One-entry hot cache for a frozen source-block/face palette. The mode
     * and every setting are part of the key. Server-thread owned, not shared. */
    public static final class Workspace {
        public enum Mode { TONAL, CHROMA, TEMPERATURE }
        private final PreparedColorSteps palette;
        private Mode mode;
        private int rgb,amount,index;
        private boolean direction,light;
        public Workspace(int[] colors){palette=new PreparedColorSteps(colors);}
        public int choose(Mode next,int color,boolean positive,int value,boolean preserveLight){
            if(mode==next&&rgb==color&&direction==positive&&amount==value&&light==preserveLight)return index;
            int result=switch(next){
                case TONAL -> palette.tonal(color,positive);
                case CHROMA -> palette.chromaSteps(color,positive,value);
                case TEMPERATURE -> palette.temperature(color,positive,value,preserveLight);
            };
            mode=next;rgb=color;direction=positive;amount=value;light=preserveLight;index=result;
            return result;
        }
    }
}
