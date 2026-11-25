import java.util.Set;
import ru.gravityforest.terrainmorph.core.SourceBlockMask;

public class SourcePrefilterOptimizationTest {
    public static void main(String[] args) {
        String[] masks = {"all", "same", "custom", "exclude", "natural", "stone"};
        String[] sources = {"all", "terrain"};
        java.util.List<Set<String>> selections = java.util.List.of(Set.of(), Set.of("minecraft:stone"));
        String[] blocks = {"minecraft:stone", "minecraft:dirt", "minecraft:oak_planks"};
        for (String mask : masks) for (String source : sources) for (Set<String> chosen : selections) {
            boolean selective = SourceBlockMask.isSelective(mask,chosen,source);
            for (String block : blocks) {
                boolean natural = block.equals("minecraft:stone") || block.equals("minecraft:dirt");
                boolean old = SourceBlockMask.allowsWithSource(mask,chosen,block,source,natural);
                // If no early eligibility scan is scheduled, the source
                // predicate must be guaranteed to allow EVERY material.
                if (!selective && !old)
                    throw new AssertionError("Filtered source incorrectly marked unrestricted: " + mask);
            }
            if ((mask.equals("custom") || mask.equals("exclude")) && chosen.isEmpty() && selective)
                throw new AssertionError("Empty source mask should not prefilter");
        }
        if (SourceBlockMask.isSelective("all",Set.of(),"all"))
            throw new AssertionError("Default unrestricted source should not be prefiltered");
        if (!SourceBlockMask.isSelective("custom",Set.of("minecraft:stone"),"all"))
            throw new AssertionError("Restricted mask was not prefiltered");
        System.out.println("SourcePrefilterOptimizationTest PASS");
    }
}
