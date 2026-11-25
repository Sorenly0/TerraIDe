package ru.gravityforest.terrainmorph.core;


public final class PaintMask {
    private PaintMask() { }
    public static final String SAME = "same";
    public static final String ALL = "all";
    public static final String CUSTOM = "custom";
    public static final String EXCLUDE = "exclude";

    public static boolean valid(String mode) {
        return SAME.equals(mode) || ALL.equals(mode) || CUSTOM.equals(mode) || EXCLUDE.equals(mode) || GradientCategories.valid(mode);
    }
    public static boolean allowsSource(String mode, String source) {
        return SAME.equals(mode) || ALL.equals(mode) || GradientCategories.matches(mode, source);
    }
    public static boolean allowsTarget(String mode, String source, String target) {
        if (!allowsSource(mode, source)) return false;
        if (SAME.equals(mode)) return MaterialFamily.compatible(source,target);
        if (ALL.equals(mode)) return true;
        return GradientCategories.matches(mode,target);
    }
    public static String title(String mode) {
        if (SAME.equals(mode)) return "То же семейство";
        if (ALL.equals(mode)) return "Все блоки";
        if (CUSTOM.equals(mode)) return "Только выбранные блоки";
        if (EXCLUDE.equals(mode)) return "Не трогать выбранные блоки";
        return GradientCategories.label(mode);
    }
}
