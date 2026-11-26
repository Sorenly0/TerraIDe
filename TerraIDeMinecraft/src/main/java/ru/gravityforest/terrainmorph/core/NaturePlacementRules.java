package ru.gravityforest.terrainmorph.core;


public final class NaturePlacementRules {
    private NaturePlacementRules() { }

    

    public static boolean topOnly(String blockId) {
        return "minecraft:grass_block".equals(blockId)
                || "minecraft:podzol".equals(blockId)
                || "minecraft:mycelium".equals(blockId);
    }

    

    public static boolean allows(String blockId, double slopeDegrees, boolean topOpen) {
        return !topOnly(blockId) || (topOpen && slopeDegrees < 30.0);
    }

    
    public static boolean allowsInward(String blockId) {
        return !topOnly(blockId);
    }
}
