import java.util.*;
import ru.gravityforest.terrainmorph.core.*;
public final class PreparedColorStepsTest {
    static int oldTonal(int rgb,int[] palette,boolean darken) {
        if (palette.length == 0) return -1;
        ColorScience.Lab current = ColorScience.toLab(rgb);
        double bestScore = Double.POSITIVE_INFINITY;
        
        final double maxStep = 0.105;
        final double idealStep = 0.038;
        int best = -1;
        for (int i = 0; i < palette.length; i++) {
            ColorScience.Lab candidate = ColorScience.toLab(palette[i]);
            double diff = candidate.l() - current.l();
            if (darken ? diff >= -0.012 : diff <= 0.012) continue;
            if (Math.abs(diff) > maxStep) continue;
            
            double chromaDifference = Math.hypot(candidate.a()-current.a(),candidate.b()-current.b());
            double score = Math.abs(Math.abs(diff) - idealStep) + 0.72 * chromaDifference;
            if (score < bestScore) { bestScore = score; best = i; }
        }
        return best;
    }
    static int oldChroma(int current,int[] palette,boolean increase) {
        ColorScience.Lab start = ColorScience.toLab(current);
        double initial = start.chroma();
        double best = Double.POSITIVE_INFINITY;
        int chosen = -1;
        for (int index = 0; index < palette.length; index++) {
            ColorScience.Lab candidate = ColorScience.toLab(palette[index]);
            double step = (candidate.chroma() - initial) * (increase ? 1 : -1);
            if (step < 0.006) continue; 
            double lightness = Math.abs(candidate.l() - start.l());
            if (lightness > 0.20) continue;
            double huePenalty = 0;
            if (initial > 0.015 && candidate.chroma() > 0.015) {
                double delta = Math.atan2(Math.sin(candidate.hue()-start.hue()), Math.cos(candidate.hue()-start.hue()));
                if (Math.abs(delta) > Math.toRadians(40)) continue;
                huePenalty = Math.abs(delta) / Math.PI;
            }
            double score = step + lightness * 0.20 + huePenalty * 0.12;
            if (score < best) { best = score; chosen = index; }
        }
        return chosen;
    }
    static int oldTemperature(int original,int[] palette,boolean warmer,int strength,boolean preserveLight) {
        if (strength <= 0 || palette.length == 0) return -1;
        ColorScience.Lab base = ColorScience.toLab(original);
        double baseline = ColorScience.warmth(original);
        double direction = warmer ? 1 : -1;
        double goal = Math.max(0, Math.min(100, strength)) * 0.00125;
        double minAdvance = 0.0025;
        int bestIndex = -1;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int i = 0; i < palette.length; i++) {
            ColorScience.Lab candidate = ColorScience.toLab(palette[i]);
            double advance = (ColorScience.warmth(palette[i]) - baseline) * direction;
            
            if (advance < minAdvance || advance > goal * 2.5 + 0.005) continue;
            double lightnessDiff = Math.abs(candidate.l() - base.l());
            double chromaDiff = Math.abs(candidate.chroma() - base.chroma());
            if (lightnessDiff > (preserveLight ? 0.15 : 0.30)) continue;
            
            double score = Math.abs(advance - goal) * 1.30
                    + lightnessDiff * (preserveLight ? 1.30 : 0.28)
                    + chromaDiff * 0.18;
            if (score < bestScore) { bestScore = score; bestIndex = i; }
        }
        return bestIndex;
    }
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args){
        Random r=new Random(774);long queries=0,visited=0;
        for(int trial=0;trial<240;trial++){
            int[] palette=new int[r.nextInt(96)];
            for(int i=0;i<palette.length;i++)palette[i]=i%4==0&&i>0?palette[i-1]:r.nextInt(1<<24);
            var prepared=new PreparedColorSteps(palette);
            var memo=new PreparedColorSteps.Workspace(palette);
            for(int q=0;q<64;q++){
                int rgb=r.nextInt(1<<24),amount=r.nextInt(101),steps=1+r.nextInt(4);
                boolean direction=r.nextBoolean(),light=r.nextBoolean();
                int tone=oldTonal(rgb,palette,direction);
                check(prepared.tonal(rgb,direction)==tone,"tonal");
                int chroma=oldChroma(rgb,palette,direction);
                check(prepared.chroma(rgb,direction)==chroma,"chroma");
                int color=rgb,index=-1;
                for(int k=0;k<steps;k++){int next=oldChroma(color,palette,direction);if(next<0)break;index=next;color=palette[index];}
                check(prepared.chromaSteps(rgb,direction,steps)==index,"multi-step");
                int temp=oldTemperature(rgb,palette,direction,amount,light);
                check(prepared.temperature(rgb,direction,amount,light)==temp,"temperature");
                var mode=PreparedColorSteps.Workspace.Mode.TEMPERATURE;
                check(memo.choose(mode,rgb,direction,amount,light)==temp,"memo");
                check(memo.choose(mode,rgb,direction,amount,light)==temp,"repeat");
                check(memo.choose(mode,rgb,!direction,amount,light)==oldTemperature(rgb,palette,!direction,amount,light),"parameter invalidation");
                check(memo.choose(PreparedColorSteps.Workspace.Mode.TONAL,rgb,direction,0,false)==tone,"mode invalidation");
                queries+=8;visited+=(long)palette.length*4;
            }
        }
        System.out.println("PreparedColorStepsTest OK: "+queries+" comparisons; "+visited+" baseline palette visits");
    }
}
