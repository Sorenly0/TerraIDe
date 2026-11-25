package ru.gravityforest.terrainmorph.core;


public final class MaskBlockCategories {
    private MaskBlockCategories() { }
    public static final String[] IDS = {"all","rock","ore","soil","sand","moss","clay","wood","leaves","snow","decor","other"};
    public static final String[] LABELS = {"Все блоки","Камень и породы","Руды","Почва и трава",
            "Песок и гравий","Мох","Глина и грязь","Древесина","Листва",
            "Снег и лёд","Строительные","Прочее"};
    public static boolean valid(String id) {
        for(String candidate:IDS)if(candidate.equals(id))return true;
        return false;
    }
    public static String label(String id) {
        for(int i=0;i<IDS.length;i++)if(IDS[i].equals(id))return LABELS[i];
        return id;
    }
    public static int index(String id) {
        for(int i=0;i<IDS.length;i++)if(IDS[i].equals(id))return i;
        return 0;
    }
    public static boolean matches(String category,String id) {
        return category.equals("all") || category.equals(classify(id));
    }
    public static String classify(String id) {
        String s=id.substring(id.indexOf(':')+1);
        if(s.endsWith("_ore") || s.endsWith("_ore_block") || s.equals("ancient_debris")
                || s.equals("coal_block") || s.equals("iron_block") || s.equals("gold_block")
                || s.equals("diamond_block") || s.equals("emerald_block") || s.equals("copper_block")
                || s.equals("lapis_block") || s.equals("redstone_block") || s.equals("netherite_block")
                || s.equals("raw_iron_block") || s.equals("raw_gold_block") || s.equals("raw_copper_block"))return "ore";
        if(s.contains("moss") || s.equals("moss_block") || s.equals("mossy_cobblestone"))return "moss";
        if(s.endsWith("_leaves") || s.equals("azalea_leaves") || s.equals("flowering_azalea_leaves"))return "leaves";
        if(s.equals("snow_block") || s.equals("ice") || s.equals("packed_ice") || s.equals("blue_ice")
                || s.equals("powder_snow"))return "snow";
        if(s.equals("sand") || s.equals("red_sand") || s.equals("gravel") || s.contains("sandstone"))return "sand";
        if(s.equals("dirt") || s.equals("coarse_dirt") || s.equals("rooted_dirt")
                || s.equals("grass_block") || s.equals("podzol") || s.equals("mycelium")
                || s.equals("farmland") || s.equals("dirt_path"))return "soil";
        if(s.equals("clay") || s.equals("mud") || s.equals("packed_mud") || s.equals("mud_bricks")
                || s.contains("terracotta") || s.equals("bricks"))return "clay";
        if(s.endsWith("_log") || s.endsWith("_wood") || s.endsWith("_planks")
                || s.endsWith("_stem") || s.endsWith("_hyphae") || s.equals("bamboo_block")
                || s.equals("stripped_bamboo_block"))return "wood";
        if(s.equals("stone") || s.contains("stone_brick") || s.contains("cobble")
                || s.contains("deepslate") || s.contains("blackstone") || s.contains("basalt")
                || s.contains("tuff") || s.contains("andesite") || s.contains("diorite")
                || s.contains("granite") || s.contains("calcite") || s.contains("dripstone")
                || s.contains("prismarine") || s.equals("netherrack") || s.equals("end_stone")
                || s.contains("quartz") || s.contains("purpur") || s.equals("smooth_stone"))return "rock";
        if(s.contains("concrete") || s.endsWith("_wool") || s.contains("glass")
                || s.endsWith("_bricks") || s.equals("obsidian") || s.equals("crying_obsidian"))return "decor";
        return "other";
    }
}
