package ru.gravityforest.terrainmorph.core;









public final class TerrainSamplingGroups {
    private TerrainSamplingGroups() { }

    public static String of(String blockId) {
        
        if (blockId.equals("minecraft:clay")) return "natural_clay";
        if (blockId.equals("minecraft:red_sand") || blockId.equals("minecraft:red_sandstone")
                || blockId.equals("minecraft:cut_red_sandstone")
                || blockId.equals("minecraft:smooth_red_sandstone")) return "red_deposits";
        String family = MaterialFamily.of(blockId);
        if (family.equals("natural_stone") || family.equals("soil")
                || family.equals("moss") || family.equals("mud")
                || family.equals("sand") || family.equals("gravel")
                || family.equals("snow_block")) {
            return "natural_terrain";
        }
        return family;
    }
}
