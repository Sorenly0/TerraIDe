package ru.gravityforest.terrainmorph.core;


public final class MaterialFamily {
    private MaterialFamily() { }
    public static String of(String id) {
        String x = id.contains(":") ? id.substring(id.indexOf(':')+1) : id;
        if (x.contains("glazed_terracotta")) return "glazed_terracotta";
        if (x.equals("terracotta") || x.endsWith("_terracotta")) return "terracotta";
        if (x.endsWith("_concrete_powder")) return "concrete_powder";
        if (x.endsWith("_concrete")) return "concrete";
        if (x.endsWith("_wool")) return "wool";
        if (x.endsWith("_stained_glass")) return "stained_glass";
        if (x.endsWith("_stained_glass_pane")) return "stained_glass_pane";
        if (x.endsWith("_carpet")) return "carpet";
        
        
        if (x.endsWith("_leaves")) return x;
        String normalized = x.startsWith("stripped_") ? x.substring("stripped_".length()) : x;
        if (normalized.endsWith("_log") || normalized.endsWith("_wood")
                || normalized.endsWith("_stem") || normalized.endsWith("_hyphae")
                || normalized.equals("bamboo_block")) return "wood_" + normalized;
        if (x.endsWith("_planks")) return x;
        if (x.equals("stone") || x.equals("tuff") || x.equals("andesite") || x.equals("diorite")
                || x.equals("granite") || x.equals("calcite") || x.equals("deepslate")
                || x.equals("cobbled_deepslate") || x.equals("cobblestone")
                || x.equals("mossy_cobblestone")
                || x.equals("polished_tuff")
                || x.equals("blackstone") || x.equals("basalt") || x.equals("smooth_basalt")
                || x.equals("dripstone_block")) return "natural_stone";
        
        if (x.equals("dirt") || x.equals("coarse_dirt") || x.equals("rooted_dirt")
                || x.equals("podzol") || x.equals("grass_block") || x.equals("mycelium")) return "soil";
        if (x.equals("sand") || x.equals("red_sand") || x.equals("sandstone")
                || x.equals("red_sandstone") || x.equals("smooth_sandstone")
                || x.equals("smooth_red_sandstone")) return "sand";
        if (x.equals("mud") || x.equals("packed_mud") || x.equals("mud_bricks")) return "mud";
        if (x.equals("moss_block")) return "moss";
        if (x.equals("mossy_stone_bricks")) return "mossy_stone_bricks";
        
        return x;
    }
    public static boolean compatible(String source, String candidate) {
        return of(source).equals(of(candidate));
    }
}
