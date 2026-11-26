package ru.gravityforest.terrainmorph.client;

import ru.gravityforest.terrainmorph.core.SourceBlockMask;
import java.util.Set;

public final class MaskModeDropdownTest {
    public static void main(String[] args) {
        String[] labels=MaskModeOptions.labels();
        if(labels.length!=2) throw new AssertionError("Expected exactly two mask options");
        if(!labels[0].equals("Трогать только эти") || !labels[1].equals("Все, кроме этих"))
            throw new AssertionError("Mask dropdown labels or order changed");
        if(!MaskModeOptions.modeForIndex(0).equals(SourceBlockMask.ONLY)
                || !MaskModeOptions.modeForIndex(1).equals(SourceBlockMask.EXCLUDE))
            throw new AssertionError("Dropdown selection mapping differs from server mask values");
        if(!MaskModeOptions.buttonLabel(SourceBlockMask.ONLY).contains("Трогать только эти")
                || !MaskModeOptions.buttonLabel(SourceBlockMask.EXCLUDE).contains("Все, кроме этих"))
            throw new AssertionError("The button must display the current selection");
        Set<String> blocks=Set.of("minecraft:diamond_block");
        if(!SourceBlockMask.allows(SourceBlockMask.ONLY,blocks,"minecraft:diamond_block"))
            throw new AssertionError("ONLY should allow selected block");
        if(SourceBlockMask.allows(SourceBlockMask.ONLY,blocks,"minecraft:stone"))
            throw new AssertionError("ONLY must reject other blocks");
        if(SourceBlockMask.allows(SourceBlockMask.EXCLUDE,blocks,"minecraft:diamond_block"))
            throw new AssertionError("EXCLUDE must reject selected block");
        if(!SourceBlockMask.allows(SourceBlockMask.EXCLUDE,blocks,"minecraft:stone"))
            throw new AssertionError("EXCLUDE should allow other blocks");
        if(!SourceBlockMask.allows(SourceBlockMask.ONLY,Set.of(),"minecraft:stone")
                || !SourceBlockMask.allows(SourceBlockMask.EXCLUDE,Set.of(),"minecraft:stone"))
            throw new AssertionError("An empty source mask must not restrict painting");
        System.out.println("MaskModeDropdownTest OK");
    }
}
