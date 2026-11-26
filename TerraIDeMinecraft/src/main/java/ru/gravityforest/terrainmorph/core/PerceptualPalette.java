package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;






public final class PerceptualPalette {
    private PerceptualPalette() { }

    public record Sample(String id, int rgb, double variation) { }
    public record Audit(double largestJump, double averageJump, int nearDuplicates, int steps) {
        public String verdict() {
            if (steps < 2) return "Нужно 2+ блока";
            if (largestJump >= 0.22) return "Резкие скачки";
            if (largestJump >= 0.12) return "Есть контраст";
            return "Плавный ряд";
        }
    }

    
    public static ColorScience.Lab interpolate(ColorScience.Lab from, ColorScience.Lab to,
                                                double position, String space) {
        double t = Math.clamp(position, 0, 1);
        double l = from.l() + (to.l() - from.l()) * t;
        if (!"oklch".equals(space)) {
            return new ColorScience.Lab(l, from.a() + (to.a()-from.a())*t,
                    from.b() + (to.b()-from.b())*t);
        }
        double c0 = from.chroma(), c1 = to.chroma();
        
        double h0 = c0 < 0.0005 ? to.hue() : from.hue();
        double h1 = c1 < 0.0005 ? from.hue() : to.hue();
        double delta = Math.atan2(Math.sin(h1-h0), Math.cos(h1-h0));
        double chroma = c0 + (c1-c0)*t;
        double hue = h0 + delta*t;
        return new ColorScience.Lab(l, Math.cos(hue)*chroma, Math.sin(hue)*chroma);
    }

    
    public static int interpolateRgb(int first, int last, double position, String space) {
        ColorScience.Lab lab = interpolate(ColorScience.toLab(first), ColorScience.toLab(last), position, space);
        return ColorScience.fromLab(gamutMap(lab));
    }
    private static ColorScience.Lab gamutMap(ColorScience.Lab input) {
        if (inGamut(input)) return input;
        double low = 0, high = 1;
        for (int i = 0; i < 20; i++) {
            double mid = (low+high)*0.5;
            ColorScience.Lab test = new ColorScience.Lab(input.l(), input.a()*mid, input.b()*mid);
            if (inGamut(test)) low = mid;
            else high = mid;
        }
        return new ColorScience.Lab(input.l(), input.a()*low, input.b()*low);
    }
    private static boolean inGamut(ColorScience.Lab value) {
        double l = cube(value.l() + 0.3963377774*value.a() + 0.2158037573*value.b());
        double m = cube(value.l() - 0.1055613458*value.a() - 0.0638541728*value.b());
        double s = cube(value.l() - 0.0894841775*value.a() - 1.2914855480*value.b());
        double r = 4.0767416621*l - 3.3077115913*m + 0.2309699292*s;
        double g = -1.2684380046*l + 2.6097574011*m - 0.3413193965*s;
        double b = -0.0041960863*l - 0.7034186147*m + 1.7076147010*s;
        return r >= -1e-7 && g >= -1e-7 && b >= -1e-7
                && r <= 1+1e-7 && g <= 1+1e-7 && b <= 1+1e-7;
    }
    private static double cube(double x) { return x*x*x; }

    




    public static List<String> ramp(Sample start, Sample end, List<Sample> candidates,
                                    int count, String interpolation, int texturePercent) {
        if (count < 2 || count > 24) throw new IllegalArgumentException("count 2..24");
        if (start.id().equals(end.id())) return List.of(start.id());
        int textureWeight = Math.clamp(texturePercent, 0, 70);
        List<String> result = new ArrayList<>();
        Set<String> used = new HashSet<>();
        result.add(start.id()); used.add(start.id()); used.add(end.id());
        List<Sample> pool = candidates.stream()
                .filter(s -> s != null && s.id() != null && !used.contains(s.id()))
                .sorted(Comparator.comparing(Sample::id)).toList();
        
        for (int i = 1; i < count - 1; i++) {
            double t = i/(double)(count-1);
            int target = interpolateRgb(start.rgb(), end.rgb(), t, interpolation);
            double targetVariation = start.variation()+(end.variation()-start.variation())*t;
            Sample best = null;
            double score = Double.POSITIVE_INFINITY;
            for (Sample sample : pool) {
                if (used.contains(sample.id())) continue;
                double error = ColorScience.distance(target, sample.rgb());
                double textureError = Math.abs(Math.clamp(sample.variation(),0,1) - targetVariation);
                
                double proposed = (1-textureWeight/100.0)*error + textureWeight/100.0*textureError*0.20;
                if (proposed < score) { best = sample; score = proposed; }
            }
            if (best == null) break;
            used.add(best.id());
            result.add(best.id());
        }
        result.add(end.id());
        return List.copyOf(result);
    }

    
    public static List<String> smoothOrder(List<String> original, List<Sample> samples, int texturePercent) {
        if (original.size() < 4) return List.copyOf(original);
        java.util.Map<String, Sample> byId = new java.util.HashMap<>();
        for (Sample sample : samples) byId.put(sample.id(), sample);
        if (original.stream().anyMatch(id -> !byId.containsKey(id))) return List.copyOf(original);
        int texture = Math.clamp(texturePercent,0,70);
        List<String> result = new ArrayList<>();
        result.add(original.get(0));
        Set<String> remaining = new HashSet<>(original.subList(1,original.size()-1));
        String last = original.get(original.size()-1);
        while (!remaining.isEmpty()) {
            String previous = result.get(result.size()-1);
            String chosen = remaining.stream().min(Comparator
                    .comparingDouble((String id) -> cost(byId.get(previous),byId.get(id),texture))
                    .thenComparing(id -> id)).orElseThrow();
            result.add(chosen);remaining.remove(chosen);
        }
        result.add(last);
        
        boolean improved = true;
        for (int pass=0; pass<12 && improved; pass++) {
            improved=false;
            for (int i=1;i<result.size()-2;i++) {
                for (int j=i+1;j<result.size()-1;j++) {
                    double before=cost(byId.get(result.get(i-1)),byId.get(result.get(i)),texture)
                            +cost(byId.get(result.get(j)),byId.get(result.get(j+1)),texture);
                    double after=cost(byId.get(result.get(i-1)),byId.get(result.get(j)),texture)
                            +cost(byId.get(result.get(i)),byId.get(result.get(j+1)),texture);
                    if (after+1e-10 < before) {
                        java.util.Collections.reverse(result.subList(i,j+1)); improved=true;
                    }
                }
            }
        }
        
        return pathCost(result,byId,texture) < pathCost(original,byId,texture) - 1e-10
                ? List.copyOf(result) : List.copyOf(original);
    }
    private static double cost(Sample a, Sample b, int texture) {
        return ColorScience.distance(a.rgb(),b.rgb())
                + (texture/100.0)*Math.abs(a.variation()-b.variation())*0.20;
    }
    private static double pathCost(List<String> ids, java.util.Map<String,Sample> colors,int weight) {
        double sum=0;
        for(int i=1;i<ids.size();i++)sum+=cost(colors.get(ids.get(i-1)),colors.get(ids.get(i)),weight);
        return sum;
    }
    public static Audit audit(List<Sample> ordered) {
        if (ordered.size()<2) return new Audit(0,0,0,ordered.size());
        double sum=0,max=0;int duplicates=0;
        for(int i=1;i<ordered.size();i++) {
            double distance=ColorScience.distance(ordered.get(i-1).rgb(),ordered.get(i).rgb());
            sum+=distance;max=Math.max(max,distance);
            if(distance<0.018)duplicates++;
        }
        return new Audit(max,sum/(ordered.size()-1),duplicates,ordered.size());
    }
}
