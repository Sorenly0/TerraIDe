package ru.gravityforest.terrainmorph.core;


public final class NatureMaterialWeights {
    private NatureMaterialWeights() { }
    
    public static int index(String role, double sample, int materialCount) {
        int[] weights = switch(role) {
            case "soil" -> new int[] {48,23,18,11};
            case "grassland" -> new int[] {62,20,11,7};
            case "grass_cover" -> new int[] {76,14,7,3};
            case "grass_dense" -> new int[] {94,4,1,1};
            case "dry_soil" -> new int[] {53,24,17,6};
            case "damp_soil" -> new int[] {44,32,10,14};
            case "rocky_soil" -> new int[] {43,30,17,10};
            
            
            case "rock_shadow" -> new int[] {36,16,18,7,23};
            case "rock_highlight" -> new int[] {49,38,4,9};
            case "moss" -> new int[] {45,16,18,14,7};
            
            case "moss_cliff" -> new int[] {48,26,18,8};
            case "rock" -> new int[] {36,29,17,9,7,2};
            case "shore" -> new int[] {28,20,22,12,12,6};
            case "talus" -> new int[] {40,20,18,13,9};
            case "weather" -> new int[] {20,22,26,8,24};
            default -> null;
        };
        if(materialCount<=0)return -1;
        if(weights==null || weights.length!=materialCount)
            return Math.min(materialCount-1,(int)(Math.clamp(sample,0,0.999999)*materialCount));
        int total=0;
        for(int w:weights)total+=w;
        double mark=Math.clamp(sample,0.0,0.999999)*total;
        int sum=0;
        for(int i=0;i<weights.length;i++) {
            sum+=weights[i];
            if(mark<sum)return i;
        }
        return weights.length-1;
    }
}
