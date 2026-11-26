package ru.gravityforest.terrainmorph.client;

import ru.gravityforest.terrainmorph.core.SourceBlockMask;

/** Labels and values shared by the mask mode selector and its tests. */
final class MaskModeOptions {
    private MaskModeOptions() { }

    static String[] labels() {
        return new String[]{"Трогать только эти", "Все, кроме этих"};
    }

    static String modeForIndex(int index) {
        return index == 0 ? SourceBlockMask.ONLY : SourceBlockMask.EXCLUDE;
    }

    static String buttonLabel(String mode) {
        return SourceBlockMask.ONLY.equals(mode) ? "Трогать только эти ▾" : "Все, кроме этих ▾";
    }
}
