package ru.gravityforest.terrainmorph.core;

import java.util.List;
import java.util.Locale;






public final class NatureEnvironment {
    private NatureEnvironment() { }

    public static final String AUTO="auto";
    public static final String[] MODES={"auto","forest","taiga","plains","swamp","jungle",
            "savanna","desert","badlands","snowy","mountains","coast"};
    public static final String[] LABELS={"По биому мира","Лес","Тайга","Равнины/луг",
            "Болото","Джунгли","Саванна","Пустыня","Бэдлендс",
            "Снежные земли","Горы","Побережье"};

    public static boolean valid(String mode) {
        for(String id:MODES)if(id.equals(mode))return true;
        return false;
    }
    public static String label(String mode) {
        for(int i=0;i<MODES.length;i++)if(MODES[i].equals(mode))return LABELS[i];
        return LABELS[0];
    }

    
    public static String fromBiome(String biomeId) {
        if (biomeId==null || biomeId.isBlank())return "plains";
        String name=biomeId.toLowerCase(Locale.ROOT);
        if(name.contains("badlands")||name.contains("mesa"))return "badlands";
        if(name.contains("desert")||name.contains("dunes")||name.contains("arid"))return "desert";
        if(name.contains("savanna")||name.contains("steppe"))return "savanna";
        if(name.contains("swamp")||name.contains("mangrove")||name.contains("marsh")||name.contains("bog"))return "swamp";
        if(name.contains("jungle")||name.contains("rainforest"))return "jungle";
        if(name.contains("snow")||name.contains("frozen")||name.contains("ice")||name.contains("grove"))return "snowy";
        if(name.contains("taiga")||name.contains("old_growth_pine")||name.contains("old_growth_spruce"))return "taiga";
        if(name.contains("beach")||name.contains("shore")||name.contains("coast")||name.contains("ocean"))return "coast";
        if(name.contains("mountain")||name.contains("peak")||name.contains("stony")||name.contains("windswept")||name.contains("highland"))return "mountains";
        if(name.contains("plains")||name.contains("meadow")||name.contains("prairie")||name.contains("flower_forest")||name.contains("cherry_grove"))return "plains";
        if(name.contains("forest")||name.contains("woods")||name.contains("woodland"))return "forest";
        return "plains";
    }
    public static String resolve(String selected,String worldBiome) {
        return valid(selected)&&!AUTO.equals(selected)?selected:fromBiome(worldBiome);
    }
    public static double moistureBias(String environment) {
        return switch(environment) {
            case "desert","badlands" -> -0.40;
            case "savanna" -> -0.24;
            case "snowy","mountains" -> -0.11;
            case "swamp" -> 0.28;
            case "jungle" -> 0.20;
            case "taiga" -> 0.06;
            case "coast" -> 0.08;
            default -> 0.0;
        };
    }
    public static boolean supportsMoss(String environment) {
        return !List.of("desert","badlands","savanna","snowy").contains(environment);
    }

    
    public static List<String> materials(String role,String environment) {
        if (role.equals("grass_cover") || role.equals("grass_dense")) {
            return switch(environment) {
                case "desert", "coast" -> ids("sand","sandstone","gravel","coarse_dirt");
                case "badlands" -> ids("red_sand","terracotta","red_sandstone","coarse_dirt");
                case "snowy" -> ids("snow_block","dirt","stone","gravel");
                case "swamp" -> ids("grass_block","mud","rooted_dirt","dirt");
                case "mountains" -> ids("grass_block","coarse_dirt","stone","gravel");
                case "taiga" -> ids("grass_block","podzol","dirt","coarse_dirt");
                case "jungle" -> ids("grass_block","rooted_dirt","dirt","mud");
                default -> ids("grass_block","dirt","coarse_dirt","podzol");
            };
        }
        if(!valid(environment)||AUTO.equals(environment))return NatureBrush.materials(role);
        return switch(environment) {
            case "desert" -> switch(role) {
                case "soil","grassland" -> ids("sand","sandstone","gravel","smooth_sandstone");
                case "dry_soil","damp_soil" -> ids("sand","sandstone","gravel","clay");
                case "rocky_soil" -> ids("sandstone","sand","gravel","stone");
                case "rock" -> ids("sandstone","stone","calcite","gravel","andesite","tuff");
                case "rock_shadow" -> ids("sandstone","stone","andesite","tuff");
                case "rock_highlight" -> ids("sandstone","calcite","smooth_sandstone","stone");
                case "moss" -> ids("sand","sandstone","clay","gravel","stone");
                case "shore" -> ids("sand","sandstone","gravel","clay","stone","red_sand");
                case "talus" -> ids("gravel","sandstone","sand","stone","tuff");
                case "strata" -> ids("sandstone","stone","calcite","tuff","gravel","andesite");
                case "weather" -> ids("sandstone","stone","gravel","sand","tuff");
                default -> NatureBrush.materials(role);
            };
            case "badlands" -> switch(role) {
                case "soil","grassland" -> ids("red_sand","terracotta","red_sandstone","orange_terracotta");
                case "dry_soil","damp_soil" -> ids("red_sand","terracotta","brown_terracotta","red_sandstone");
                case "rocky_soil" -> ids("terracotta","red_sandstone","red_sand","stone");
                case "rock" -> ids("terracotta","red_sandstone","brown_terracotta","orange_terracotta","stone","calcite");
                case "rock_shadow" -> ids("brown_terracotta","terracotta","red_sandstone","stone");
                case "rock_highlight" -> ids("orange_terracotta","terracotta","red_sandstone","calcite");
                case "moss" -> ids("red_sand","terracotta","brown_terracotta","red_sandstone","stone");
                case "shore" -> ids("red_sand","red_sandstone","terracotta","gravel","clay","stone");
                case "talus" -> ids("red_sandstone","terracotta","red_sand","gravel","stone");
                case "strata" -> ids("terracotta","orange_terracotta","red_sandstone","brown_terracotta","white_terracotta","red_sand");
                case "weather" -> ids("terracotta","red_sandstone","brown_terracotta","orange_terracotta","stone");
                default -> NatureBrush.materials(role);
            };
            case "taiga" -> switch(role) {
                case "soil" -> ids("podzol","coarse_dirt","rooted_dirt","dirt");
                case "grassland" -> ids("podzol","grass_block","dirt","coarse_dirt");
                case "dry_soil" -> ids("coarse_dirt","podzol","dirt","rooted_dirt");
                case "damp_soil" -> ids("rooted_dirt","podzol","mud","dirt");
                default -> NatureBrush.materials(role);
            };
            case "forest" -> switch(role) {
                case "soil" -> ids("dirt","rooted_dirt","coarse_dirt","grass_block");
                case "grassland" -> ids("grass_block","dirt","rooted_dirt","coarse_dirt");
                case "dry_soil" -> ids("coarse_dirt","dirt","rooted_dirt","grass_block");
                default -> NatureBrush.materials(role);
            };
            case "plains" -> switch(role) {
                case "soil","grassland" -> ids("grass_block","dirt","coarse_dirt","rooted_dirt");
                case "dry_soil" -> ids("dirt","coarse_dirt","grass_block","rooted_dirt");
                case "damp_soil" -> ids("dirt","mud","clay","grass_block");
                
                
                case "moss" -> ids("moss_block","mossy_cobblestone","rooted_dirt","podzol","tuff");
                default -> NatureBrush.materials(role);
            };
            case "swamp" -> switch(role) {
                case "soil","grassland" -> ids("mud","rooted_dirt","grass_block","dirt");
                case "dry_soil" -> ids("rooted_dirt","dirt","coarse_dirt","mud");
                case "damp_soil" -> ids("mud","rooted_dirt","clay","dirt");
                case "moss" -> ids("moss_block","mossy_cobblestone","rooted_dirt","mud","clay");
                case "shore" -> ids("mud","clay","gravel","rooted_dirt","stone","sand");
                default -> NatureBrush.materials(role);
            };
            case "jungle" -> switch(role) {
                case "soil" -> ids("rooted_dirt","dirt","grass_block","mud");
                case "grassland" -> ids("grass_block","rooted_dirt","dirt","mud");
                case "dry_soil" -> ids("dirt","coarse_dirt","rooted_dirt","grass_block");
                case "damp_soil" -> ids("mud","rooted_dirt","dirt","clay");
                case "moss" -> ids("moss_block","mossy_cobblestone","rooted_dirt","mud","dirt");
                default -> NatureBrush.materials(role);
            };
            case "savanna" -> switch(role) {
                case "soil","grassland" -> ids("coarse_dirt","grass_block","dirt","rooted_dirt");
                case "dry_soil" -> ids("coarse_dirt","dirt","rooted_dirt","terracotta");
                case "damp_soil" -> ids("dirt","coarse_dirt","clay","rooted_dirt");
                case "moss" -> ids("coarse_dirt","dirt","grass_block","terracotta","rooted_dirt");
                default -> NatureBrush.materials(role);
            };
            case "snowy" -> switch(role) {
                case "soil","grassland" -> ids("snow_block","dirt","stone","gravel");
                case "dry_soil" -> ids("stone","gravel","dirt","snow_block");
                case "damp_soil" -> ids("snow_block","dirt","clay","stone");
                case "rock_highlight" -> ids("calcite","stone","snow_block","andesite");
                case "moss" -> ids("snow_block","stone","dirt","gravel","calcite");
                default -> NatureBrush.materials(role);
            };
            case "mountains" -> switch(role) {
                case "soil","grassland" -> ids("stone","gravel","coarse_dirt","dirt");
                case "dry_soil" -> ids("gravel","stone","coarse_dirt","tuff");
                case "damp_soil" -> ids("stone","gravel","dirt","clay");
                case "rocky_soil" -> ids("stone","gravel","tuff","andesite");
                case "moss" -> ids("stone","mossy_cobblestone","moss_block","tuff","gravel");
                default -> NatureBrush.materials(role);
            };
            case "coast" -> switch(role) {
                case "soil","grassland" -> ids("sand","gravel","dirt","clay");
                case "dry_soil" -> ids("sand","sandstone","gravel","dirt");
                case "damp_soil" -> ids("clay","gravel","mud","sand");
                case "rocky_soil" -> ids("gravel","stone","sand","sandstone");
                case "shore" -> ids("sand","gravel","clay","stone","sandstone","mud");
                default -> NatureBrush.materials(role);
            };
            default -> NatureBrush.materials(role);
        };
    }
    private static List<String> ids(String... names) {
        return java.util.Arrays.stream(names).map(name -> "minecraft:" + name).toList();
    }
}
