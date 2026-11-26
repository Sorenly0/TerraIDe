package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;


public final class GradientWeights {
    private GradientWeights() { }

    

    public static List<Integer> normalize(List<String> ids, List<Integer> values) {
        if (ids.size() != values.size()) throw new IllegalArgumentException("sizes");
        if (ids.isEmpty()) return List.of();
        long total = 0;
        for (int value : values) total += Math.max(0, value);
        List<Integer> result = new ArrayList<>(ids.size());
        List<Double> fractional = new ArrayList<>(ids.size());
        int remainder = 100;
        for (int i = 0; i < ids.size(); i++) {
            double amount = total == 0 ? 100.0 / ids.size()
                    : Math.max(0, values.get(i)) * 100.0 / total;
            int whole = (int)Math.floor(amount);
            result.add(whole);
            fractional.add(amount - whole);
            remainder -= whole;
        }
        while (remainder-- > 0) {
            int best = 0;
            for (int i = 1; i < ids.size(); i++)
                if (fractional.get(i) > fractional.get(best)) best = i;
            result.set(best, result.get(best) + 1);
            fractional.set(best, -1.0);
        }
        return List.copyOf(result);
    }

    
    public static List<Integer> set(List<String> ids, List<Integer> current, int index, int percent) {
        if (index < 0 || index >= ids.size()) throw new IndexOutOfBoundsException();
        if (ids.size() == 1) return List.of(100);
        List<Integer> normalized = normalize(ids, current);
        int chosen = Math.clamp(percent, 0, 100);
        int left = 100 - chosen;
        List<String> others = new ArrayList<>();
        List<Integer> otherWeights = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) if (i != index) {
            others.add(ids.get(i));
            otherWeights.add(normalized.get(i));
        }
        
        List<Integer> proportions = normalize(others, otherWeights);
        List<Integer> output = new ArrayList<>(java.util.Collections.nCopies(ids.size(), 0));
        output.set(index, chosen);
        int remainder = left;
        List<Double> fractional = new ArrayList<>();
        for (int j = 0; j < proportions.size(); j++) {
            double scaled = proportions.get(j) * left / 100.0;
            int whole = (int)Math.floor(scaled);
            int realIndex = j < index ? j : j + 1;
            output.set(realIndex, whole);
            remainder -= whole;
            fractional.add(scaled - whole);
        }
        while (remainder-- > 0) {
            int best = 0;
            for (int j = 1; j < fractional.size(); j++)
                if (fractional.get(j) > fractional.get(best)) best = j;
            int realIndex = best < index ? best : best + 1;
            output.set(realIndex, output.get(realIndex) + 1);
            fractional.set(best, -1.0);
        }
        return List.copyOf(output);
    }

    
    public static int index(double influence, List<Integer> weights) {
        if (weights.isEmpty()) throw new IllegalArgumentException("empty");
        if (weights.size() == 1) return 0;
        int sum=0;
        for(int w:weights) sum += Math.max(0,w);
        if(sum==0) return 0;
        double distance = 1.0 - Math.clamp(influence,0.0,1.0);
        double fraction = distance * distance * sum;
        double cumulative=0;
        int last=0;
        for(int i=0;i<weights.size();i++) {
            int w=Math.max(0,weights.get(i));
            if(w==0) continue;
            cumulative+=w;
            last=i;
            if(fraction<cumulative) return i;
        }
        return last;
    }
}
