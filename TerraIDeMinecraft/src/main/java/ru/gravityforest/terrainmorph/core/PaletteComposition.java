package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;


public final class PaletteComposition {
    private PaletteComposition() { }

    public static List<Integer> blend(List<String> ids, List<Integer> previous,
                                      Map<String,Integer> observed, String mode) {
        if (ids.isEmpty()) return List.of();
        if (!GradientImport.validMode(mode)) throw new IllegalArgumentException("Unknown import mode");
        List<Integer> normalized=GradientWeights.normalize(ids,previous);
        long total=0;
        for (String id:ids)total+=Math.max(0,observed.getOrDefault(id,0));
        if (total<=0) return normalized;
        int sampleWeight=switch(mode) {
            case "replace" -> 100;
            case "merge" -> 50;
            default -> 35;
        };
        List<Integer> blended=new ArrayList<>(ids.size());
        for(int i=0;i<ids.size();i++) {
            double old=normalized.get(i);
            double sampled=100.0*Math.max(0,observed.getOrDefault(ids.get(i),0))/total;
            
            blended.add((int)Math.round(((100-sampleWeight)*old+sampleWeight*sampled)*100));
        }
        return GradientWeights.normalize(ids,blended);
    }
}
