package ru.gravityforest.terrainmorph.client;

import java.util.*;
import ru.gravityforest.terrainmorph.core.GradientCategories;
import ru.gravityforest.terrainmorph.core.GradientWeights;

/** Derived UI state, recalculated only when the corresponding input changes. */
final class EditorDerivedState {
    private String tool,category,shape;
    private int[] sliders;
    private List<String> visibleInput=List.of(),weightInput=List.of();
    private String visibleCategory;
    private boolean all;
    private List<Integer> visible=List.of(),normalized=List.of(),rawWeights=List.of();

    int[] sliders(String t,String c,String s) {
        if(sliders==null||!Objects.equals(tool,t)||!Objects.equals(category,c)||!Objects.equals(shape,s)){
            sliders=ToolSliderCatalog.activeSliders(t,c,s);tool=t;category=c;shape=s;
        }
        return sliders; // read-only borrowed by the screen
    }
    List<Integer> visible(List<String> stops,String cat,boolean showAll) {
        if(!visibleInput.equals(stops)||!Objects.equals(visibleCategory,cat)||all!=showAll){
            var result=new ArrayList<Integer>();
            for(int i=0;i<stops.size();i++)if(showAll||GradientCategories.matches(cat,stops.get(i)))result.add(i);
            visible=List.copyOf(result);visibleInput=List.copyOf(stops);visibleCategory=cat;all=showAll;
        }
        return visible;
    }
    List<Integer> normalized(List<String> stops,List<Integer> weights) {
        if(!weightInput.equals(stops)||!rawWeights.equals(weights)){
            normalized=GradientWeights.normalize(stops,weights);
            weightInput=List.copyOf(stops);rawWeights=List.copyOf(weights);
        }
        return normalized;
    }
}
