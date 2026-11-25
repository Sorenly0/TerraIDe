package ru.gravityforest.terrainmorph.core;

public final class MaskRules {
    private MaskRules() { }
    public static boolean source(String mask,String id) {
        return PaintMask.SAME.equals(mask)||PaintMask.ALL.equals(mask)||GradientCategories.matches(mask,id);
    }
    public static boolean target(String mask,String sourceId,String targetId) {
        if(PaintMask.ALL.equals(mask))return true;
        if(PaintMask.SAME.equals(mask))return MaterialFamily.compatible(sourceId,targetId);
        return GradientCategories.matches(mask,targetId);
    }
}
