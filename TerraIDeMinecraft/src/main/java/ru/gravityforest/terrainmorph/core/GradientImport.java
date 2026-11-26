package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;


public final class GradientImport {
    private GradientImport() { }
    public record Result(List<String> stops, List<Integer> weights, int added) { }
    public static boolean validMode(String mode) {return "append".equals(mode)||"replace".equals(mode)||"merge".equals(mode)||"sort".equals(mode);}
    public static Result importStops(List<String> current, List<Integer> weights, List<String> imported,
                                     String mode, int maxStops) {
        if(!validMode(mode))throw new IllegalArgumentException("Unknown import mode");
        if(maxStops<1)throw new IllegalArgumentException("Invalid capacity");
        List<String> next=new ArrayList<>("replace".equals(mode)?List.of():current);
        List<Integer> nextWeights=new ArrayList<>("replace".equals(mode)?List.of():weights);
        while(nextWeights.size()<next.size())nextWeights.add(1);
        int added=0;
        boolean merged=false;
        for(String id:imported) {
            if(id==null||id.isBlank())continue;
            int existing=next.indexOf(id);
            if(existing>=0) {
                if("merge".equals(mode)) {nextWeights.set(existing,nextWeights.get(existing)+10);merged=true;}
                continue;
            }
            if(next.size()>=maxStops)continue;
            next.add(id);nextWeights.add("merge".equals(mode)?10:1);added++;
        }
        if(added==0&&!merged)return new Result(List.copyOf(next),List.copyOf(nextWeights),0);
        return new Result(List.copyOf(next),GradientWeights.normalize(next,nextWeights),added);
    }
}
