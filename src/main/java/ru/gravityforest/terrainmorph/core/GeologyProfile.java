package ru.gravityforest.terrainmorph.core;

import java.util.List;


public final class GeologyProfile {
    private GeologyProfile() { }
    public enum Type { GRAY_STONE, DEEPSLATE, TUFF, SANDSTONE, RED_BEDS, VOLCANIC, LIGHT_STONE }
    public static final String[] MODES={"auto","gray","deepslate","tuff","sandstone","red_beds","volcanic","light"};
    public static final String[] LABELS={"Авто по породе","Серый камень","Глубинный сланец","Туф",
            "Песчаник","Красные породы","Вулканическая порода","Светлая порода"};
    public static boolean validMode(String value) {
        for(String mode:MODES)if(mode.equals(value))return true;
        return false;
    }
    public static String label(String value) {
        for(int i=0;i<MODES.length;i++)if(MODES[i].equals(value))return LABELS[i];
        return LABELS[0];
    }
    public static Type resolve(String mode,String sourceId,String parentId) {
        if(mode==null||mode.equals("auto"))return infer(sourceId,parentId);
        return switch(mode) {
            case "gray" -> Type.GRAY_STONE;
            case "deepslate" -> Type.DEEPSLATE;
            case "tuff" -> Type.TUFF;
            case "sandstone" -> Type.SANDSTONE;
            case "red_beds" -> Type.RED_BEDS;
            case "volcanic" -> Type.VOLCANIC;
            case "light" -> Type.LIGHT_STONE;
            default -> infer(sourceId,parentId);
        };
    }
    public static Type infer(String sourceId,String nearbyRockId) {
        String id=sourceId==null?"":sourceId;
        if(!looksRock(id))id=nearbyRockId==null?"":nearbyRockId;
        if(id.contains("red_sandstone")||id.contains("terracotta"))return Type.RED_BEDS;
        if(id.contains("sandstone"))return Type.SANDSTONE;
        if(id.contains("deepslate"))return Type.DEEPSLATE;
        if(id.contains("basalt")||id.contains("blackstone"))return Type.VOLCANIC;
        if(id.contains("calcite")||id.contains("diorite"))return Type.LIGHT_STONE;
        if(id.contains("tuff"))return Type.TUFF;
        return Type.GRAY_STONE;
    }
    public static boolean looksRock(String id) {
        if(id==null)return false;
        return id.contains("stone")||id.contains("andesite")||id.contains("diorite")
                ||id.contains("granite")||id.contains("tuff")||id.contains("basalt")
                ||id.contains("calcite")||id.contains("deepslate")||id.contains("terracotta");
    }
    
    public static List<String> materials(String role,Type type) {
        String[] names=switch(type) {
            case GRAY_STONE -> switch(role) {
                
                
                
                case "rock_shadow" -> new String[]{"tuff","stone","andesite","deepslate","cobblestone"};
                case "rock_highlight" -> new String[]{"stone","andesite","stone","diorite"};
                case "talus" -> new String[]{"cobblestone","stone","andesite","gravel"};
                case "strata" -> new String[]{"stone","andesite","stone","tuff"};
                
                
                case "weather" -> new String[]{"cobblestone","andesite","stone","tuff","stone"};
                default -> new String[]{"stone","andesite","cobblestone","tuff"};
            };
            case DEEPSLATE -> new String[]{"deepslate","cobbled_deepslate","deepslate","tuff"};
            case TUFF -> new String[]{"tuff","stone","tuff","andesite"};
            case SANDSTONE -> new String[]{"sandstone","smooth_sandstone","sandstone","cut_sandstone"};
            case RED_BEDS -> switch(role) {
                case "rock_shadow" -> new String[]{"red_sandstone","terracotta","red_sandstone","brown_terracotta"};
                case "rock_highlight" -> new String[]{"red_sandstone","orange_terracotta","red_sandstone","terracotta"};
                case "strata" -> new String[]{"red_sandstone","terracotta","orange_terracotta","brown_terracotta"};
                default -> new String[]{"red_sandstone","terracotta","red_sandstone","orange_terracotta"};
            };
            case VOLCANIC -> new String[]{"basalt","smooth_basalt","basalt","blackstone"};
            case LIGHT_STONE -> new String[]{"calcite","diorite","calcite","stone"};
        };
        return java.util.Arrays.stream(names).map(n->"minecraft:"+n).toList();
    }
    


    public static boolean redBedSource(String id) {
        if (id == null) return false;
        String name = id.substring(id.lastIndexOf(':') + 1);
        return name.contains("terracotta") || name.equals("red_sand")
                || name.equals("red_sandstone") || name.startsWith("red_sandstone_")
                || name.startsWith("smooth_red_sandstone") || name.startsWith("cut_red_sandstone")
                || name.startsWith("chiseled_red_sandstone");
    }
    




    public static boolean redPaletteAllowed(String mode,String environment,String sourceId) {
        if ("red_beds".equals(mode)) return true;
        if (mode != null && !"auto".equals(mode) && validMode(mode)) return false;
        if (sourceId == null) return false;
        String id = sourceId.substring(sourceId.lastIndexOf(':') + 1);
        
        
        
        
        if (!"badlands".equals(environment)) return false;
        boolean explicitRedParent = id.equals("red_sand") || id.contains("red_sandstone");
        return explicitRedParent || id.contains("terracotta");
    }

    

    public static boolean allowedNatureCandidate(String candidateId, String sourceId,
                                                  String environment, String geologyMode) {
        return !redBedSource(candidateId) || redPaletteAllowed(geologyMode,environment,sourceId);
    }

    public static boolean rockRole(String role) {
        return List.of("rock","rock_shadow","rock_highlight","strata","talus","weather").contains(role);
    }
    public static List<String> compatible(String role,String environment,String sourceId,String nearbyRockId) {
        return compatible(role,environment,sourceId,nearbyRockId,"auto");
    }
    public static List<String> compatible(String role,String environment,String sourceId,String nearbyRockId,
                                          String geologyMode) {
        boolean redAllowed = redPaletteAllowed(geologyMode,environment,sourceId);
        
        
        
        
        String safeSourceId = !redAllowed && redBedSource(sourceId)
                ? "minecraft:stone" : sourceId;
        String safeNearbyRock = !redAllowed && redBedSource(nearbyRockId)
                ? "minecraft:stone" : nearbyRockId;
        String safeEnvironment = !redAllowed && "badlands".equals(environment)
                ? "mountains" : environment;
        List<String> palette = rockRole(role)
                ? materials(role,resolve(geologyMode,safeSourceId,safeNearbyRock))
                : NatureEnvironment.materials(role,safeEnvironment);
        if (redAllowed) return palette;
        
        
        
        String substitute = rockRole(role) || role.equals("rocky_soil")
                ? "minecraft:stone" : "minecraft:coarse_dirt";
        return palette.stream().map(id -> redBedSource(id) ? substitute : id).toList();
    }
}
