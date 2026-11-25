package ru.gravityforest.terrainmorph;

import java.util.*;
import net.minecraft.block.Block;
import ru.gravityforest.terrainmorph.core.ColorMatchMemo;

/** One immutable face palette with lazily allocated, server-owned lookup state. */
final class FaceMaterialWorkspace {
    private final List<MaterialCandidate> candidates;
    private ColorMatchMemo<Block,MaterialCandidate> selection;
    private Map<String,MaterialCandidate> lookup;
    private Map<String,MaterialCandidateSelector.StepPalette> steps;
    FaceMaterialWorkspace(List<MaterialCandidate> candidates){this.candidates=List.copyOf(candidates);}
    List<MaterialCandidate> candidates(){return candidates;}
    ColorMatchMemo<Block,MaterialCandidate> selection(){
        if(selection==null)selection=new ColorMatchMemo<>();
        else if(selection.size()>32768)selection.clear();
        return selection;
    }
    Map<String,MaterialCandidate> lookup(){
        if(lookup==null)lookup=TerrainMorphMod.materialLookup(candidates);
        return lookup;
    }
    Map<String,MaterialCandidateSelector.StepPalette> steps(){
        if(steps==null)steps=new HashMap<>();
        return steps;
    }
}
