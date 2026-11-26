import java.util.Set;
import ru.gravityforest.terrainmorph.core.PaintMask;
import ru.gravityforest.terrainmorph.core.ToolMaterialPolicy;

public final class ToolMaterialPolicyTest {
    public static void main(String[] args) {
        String stone="minecraft:stone", diamond="minecraft:diamond_block", moss="minecraft:moss_block";
        for (String id : new String[]{"gradient_brush","saturation","temperature","tonal_median",
                "rgb_gaussian","nature_moss","biome_brush"}) {
            if (ToolMaterialPolicy.hasExplicitBlockPicker(id))
                throw new AssertionError("Only the ordinary brush may have the shared block picker: "+id);
        }
        if (!ToolMaterialPolicy.hasExplicitBlockPicker("single_brush"))
            throw new AssertionError("Ordinary brush must expose its selected block");
        if (!ToolMaterialPolicy.hasOwnGradientPalette("gradient_brush")
                || ToolMaterialPolicy.hasOwnGradientPalette("saturation"))
            throw new AssertionError("Only the gradient brush owns gradient material stops");
        if (!ToolMaterialPolicy.defaultAutomaticMask("saturation").equals(PaintMask.SAME)
                || !ToolMaterialPolicy.defaultAutomaticMask("nature_moss").equals(PaintMask.SAME))
            throw new AssertionError("Automatic modes must start with compatible safe candidates");
        if (!ToolMaterialPolicy.allows("gradient_brush", PaintMask.CUSTOM, Set.of(), stone, moss)
                || !ToolMaterialPolicy.allows("single_brush", PaintMask.CUSTOM, Set.of(), stone, diamond))
            throw new AssertionError("Explicit block / gradient stages must override legacy target masks");
        if (!ToolMaterialPolicy.allows("nature_moss", PaintMask.SAME, Set.of(), stone, moss)
                || !ToolMaterialPolicy.allows("nature_cliff", PaintMask.CUSTOM, Set.of(), stone, moss))
            throw new AssertionError("Nature must use its own geological material choices");
        if (ToolMaterialPolicy.allows("saturation", PaintMask.CUSTOM, Set.of(moss), stone, diamond)
                || !ToolMaterialPolicy.allows("saturation", PaintMask.CUSTOM, Set.of(moss), stone, moss))
            throw new AssertionError("Advanced explicit masks still work where the engine uses them");
        if (!ToolMaterialPolicy.normalizedMode(PaintMask.CUSTOM,0).equals(PaintMask.ALL))
            throw new AssertionError("Empty custom masks must not disable painting");
        System.out.println("PASS material ownership/automatic target policy");
    }
}
