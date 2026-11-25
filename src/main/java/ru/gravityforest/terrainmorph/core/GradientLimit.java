package ru.gravityforest.terrainmorph.core;

/** Number of gradient materials permitted by the user's editor settings. */
public final class GradientLimit {
    public static final int DEFAULT = 24;
    public static final int MAX = 96;
    private static final int[] OPTIONS = {24, 32, 48, 64, 96};

    private GradientLimit() { }

    public static boolean valid(int value) {
        for (int option : OPTIONS) if (option == value) return true;
        return false;
    }

    public static int restore(int value) {
        return valid(value) ? value : DEFAULT;
    }

    public static int next(int current) {
        for (int i = 0; i < OPTIONS.length; i++)
            if (OPTIONS[i] == current) return OPTIONS[(i + 1) % OPTIONS.length];
        return DEFAULT;
    }
}
