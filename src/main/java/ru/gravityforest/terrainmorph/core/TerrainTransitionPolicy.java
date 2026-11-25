package ru.gravityforest.terrainmorph.core;






public final class TerrainTransitionPolicy {
    private TerrainTransitionPolicy() { }

    public static boolean rareSediment(String blockId) {
        return "minecraft:clay".equals(blockId);
    }

    private static boolean redDeposit(String blockId) {
        return blockId.equals("minecraft:red_sand") || blockId.equals("minecraft:red_sandstone")
                || blockId.equals("minecraft:smooth_red_sandstone")
                || blockId.equals("minecraft:cut_red_sandstone");
    }

    


    public static boolean automaticCompatible(String sourceId, String destinationId) {
        if (rareSediment(sourceId) || rareSediment(destinationId))
            return sourceId.equals(destinationId);
        if (redDeposit(sourceId) != redDeposit(destinationId)) return false;
        if (MaterialFamily.compatible(sourceId, destinationId)) return true;
        return TerrainSamplingGroups.of(sourceId).equals("natural_terrain")
                && TerrainSamplingGroups.of(destinationId).equals("natural_terrain");
    }

    

    public static boolean allowsAutomaticClay(String sourceId, String destinationId,
                                              boolean explicitDestination) {
        return explicitDestination || !rareSediment(destinationId)
                || rareSediment(sourceId);
    }

    

    public static boolean allowsNatureClay(String sourceId, String destinationId,
                                          double waterProximity, double slopeDegrees) {
        return !rareSediment(destinationId) || rareSediment(sourceId)
                || (waterProximity >= 0.24 && slopeDegrees <= 60.0);
    }
}
