package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;




public final class GradientCategories {
    private GradientCategories() { }

    public static final String[] IDS = {
        "stone", "wood", "soil", "sand", "mud", "moss",
        "concrete", "wool", "terracotta", "glass", "leaves", "other", "all"
    };
    public static final String[] LABELS = {
        "Камень", "Древесина", "Почва", "Песок", "Грязь", "Мох",
        "Бетон", "Шерсть", "Терракота", "Стекло", "Листва", "Другое", "Все"
    };
    public static final String[] BUTTONS = {
        "Камень", "Дерево", "Почва", "Песок", "Грязь", "Мох",
        "Бетон", "Шерсть", "Террак.", "Стекло", "Листва", "Другое", "Все"
    };
    public static boolean valid(String category) {
        for (String id : IDS) if (id.equals(category)) return true;
        return false;
    }
    public static String label(String category) {
        for (int i=0;i<IDS.length;i++) if (IDS[i].equals(category)) return LABELS[i];
        return category;
    }
    public static boolean matches(String category, String blockId) {
        if (category.equals("all")) return true;
        String family=MaterialFamily.of(blockId);
        String x=blockId.contains(":")?blockId.substring(blockId.indexOf(':')+1):blockId;
        return switch(category) {
            case "stone" -> family.equals("natural_stone") || family.equals("mossy_stone_bricks");
            case "wood" -> x.endsWith("_planks") || x.endsWith("_log")
                || x.endsWith("_wood") || x.endsWith("_stem") || x.endsWith("_hyphae")
                || x.equals("bamboo_block") || x.equals("stripped_bamboo_block");
            case "leaves" -> x.endsWith("_leaves");
            case "soil" -> family.equals("soil");
            case "sand" -> family.equals("sand");
            case "mud" -> family.equals("mud");
            case "moss" -> family.equals("moss") || family.equals("mossy_stone_bricks");
            case "concrete" -> family.equals("concrete") || family.equals("concrete_powder");
            case "wool" -> family.equals("wool") || family.equals("carpet");
            case "terracotta" -> family.equals("terracotta") || family.equals("glazed_terracotta");
            case "glass" -> family.equals("stained_glass") || family.equals("stained_glass_pane");
            case "other" -> !List.of(IDS).subList(0, IDS.length-2).stream().anyMatch(c -> matches(c,blockId));
            default -> false;
        };
    }
    
    public static String infer(String blockId) {
        for (String id : IDS) {
            if (!id.equals("all") && matches(id, blockId)) return id;
        }
        return "other";
    }
    public static List<String> enabled(String category, List<String> stops) {
        if (!valid(category)) return List.of();
        List<String> result = new ArrayList<>();
        for (String block : stops) if (matches(category, block)) result.add(block);
        return List.copyOf(result);
    }
}
