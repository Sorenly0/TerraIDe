import java.util.Set;
import ru.gravityforest.terrainmorph.core.SourceBlockMask;

public final class SourceBlockMaskTest {
    public static void main(String[] args) {
        Set<String> blocks=Set.of("minecraft:stone", "minecraft:dirt");
        assert SourceBlockMask.allows("custom",blocks,"minecraft:stone");
        assert !SourceBlockMask.allows("custom",blocks,"minecraft:granite");
        assert !SourceBlockMask.allows("exclude",blocks,"minecraft:stone");
        assert SourceBlockMask.allows("exclude",blocks,"minecraft:granite");
        assert SourceBlockMask.allows("exclude",Set.of(),"minecraft:stone");
        // Both modes are unrestricted when no blocks have been selected.
        assert SourceBlockMask.allows("custom",Set.of(),"minecraft:stone");
        assert SourceBlockMask.allows("custom",Set.of(),"minecraft:diamond_block");
        assert SourceBlockMask.allows("exclude",Set.of(),"minecraft:diamond_block");
        // The server path and preview path must agree for an empty ONLY-list,
        // including when the legacy terrain-only filter was previously enabled.
        assert SourceBlockMask.allowsWithSource("custom",Set.of(),"minecraft:stone","terrain",true);
        assert SourceBlockMask.allowsWithSource("custom",Set.of(),"minecraft:diamond_block","terrain",false);
        assert SourceBlockMask.allowsWithSource("custom",Set.of(),"minecraft:diamond_block","all",false);
        Set<String> onlyDiamond = Set.of("minecraft:diamond_block");
        // The legacy natural-terrain filter must not silently reject an explicit allow-list.
        assert SourceBlockMask.allowsWithSource("custom", onlyDiamond, "minecraft:diamond_block", "terrain", false);
        assert !SourceBlockMask.allowsWithSource("custom", onlyDiamond, "minecraft:stone", "terrain", true);
        assert SourceBlockMask.allowsWithSource("custom", onlyDiamond, "minecraft:diamond_block", "all", false);
        assert !SourceBlockMask.allowsWithSource("exclude", onlyDiamond, "minecraft:diamond_block", "all", false);
        assert SourceBlockMask.allowsWithSource("exclude", onlyDiamond, "minecraft:stone", "terrain", true);
        assert SourceBlockMask.allowsWithSource("exclude", onlyDiamond, "minecraft:stone", "terrain", false);
        assert SourceBlockMask.allowsWithSource("exclude", onlyDiamond, "minecraft:stone", "all", false);
        // Even the legacy "terrain" source filter may not silently restrict
        // the two explicit block-mask modes, whether the list is empty or not.
        for (String mode : new String[]{"custom", "exclude"}) {
            for (String source : new String[]{"terrain", "all"}) {
                for (boolean natural : new boolean[]{true, false}) {
                    assert SourceBlockMask.allowsWithSource(mode, Set.of(), "minecraft:diamond_block", source, natural);
                    assert SourceBlockMask.allowsWithSource(mode, Set.of(), "minecraft:stone", source, natural);
                }
            }
        }
        assert SourceBlockMask.allowsWithSource("exclude", onlyDiamond, "minecraft:stone", "terrain", false);
        assert SourceBlockMask.allowsWithSource("exclude", onlyDiamond, "minecraft:dirt", "terrain", false);
        assert !SourceBlockMask.allowsWithSource("exclude", onlyDiamond, "minecraft:diamond_block", "terrain", false);
        // Old legacy modes still preserve their separate source filter.
        assert !SourceBlockMask.allowsWithSource("all", Set.of(), "minecraft:diamond_block", "terrain", false);
        assert SourceBlockMask.allowsWithSource("all", Set.of(), "minecraft:stone", "terrain", true);
        System.out.println("PASS source block allow/exclude modes");
    }
}
