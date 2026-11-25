import ru.gravityforest.terrainmorph.core.NatureSettingsProfile;
import java.util.Arrays;

public final class NaturePaintingLookTest {
    public static void main(String[] args) {
        int[] initial = {32,25,10,6,-64,320,42,5,6,0};
        String[] labels = NatureSettingsProfile.quickPresetLabels();
        if (labels.length != 5) throw new AssertionError("Unexpected look count");
        if (!"Свой".equals(NatureSettingsProfile.currentLookLabel(initial)))
            throw new AssertionError("A manually configured brush is not a preset");
        for (int i = 0; i < labels.length; i++) {
            int[] selected = NatureSettingsProfile.applyQuickPreset(i,initial);
            if (!labels[i].equals(NatureSettingsProfile.currentLookLabel(selected)))
                throw new AssertionError("Displayed name does not reflect the selected look " + i);
            if (selected[4] != -64 || selected[5] != 320 || selected[6] != 42
                    || selected[8] != 6 || selected[9] != 0)
                throw new AssertionError("A painting look changed unrelated settings");
            int[] adjusted = selected.clone();
            adjusted[3] = Math.max(0, adjusted[3] - 1);
            if (!"Свой".equals(NatureSettingsProfile.currentLookLabel(adjusted)))
                throw new AssertionError("Manual detail changes must show a custom look");
        }
        if (labels == NatureSettingsProfile.quickPresetLabels())
            throw new AssertionError("Preset names should not expose the backing array");
        if (Arrays.equals(NatureSettingsProfile.applyQuickPreset(0,initial),initial))
            throw new AssertionError("Look should actually change brush settings");
        System.out.println("NaturePaintingLookTest passed");
    }
}
