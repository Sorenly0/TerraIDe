import java.util.List;
import ru.gravityforest.terrainmorph.core.GradientHelp;

public class GradientHelpPinnedTest {
    public static void main(String[] args) {
        List<GradientHelp.Sample> nearby = List.of(
                new GradientHelp.Sample("minecraft:stone", 0x777777, 0.25),
                new GradientHelp.Sample("minecraft:andesite", 0x858585, 0.26),
                new GradientHelp.Sample("minecraft:tuff", 0x737875, 0.28),
                new GradientHelp.Sample("minecraft:calcite", 0xDDDDDD, 0.12),
                new GradientHelp.Sample("minecraft:diorite", 0xCCCCCC, 0.22),
                new GradientHelp.Sample("minecraft:gravel", 0x888888, 0.42),
                new GradientHelp.Sample("minecraft:deepslate", 0x535353, 0.27),
                new GradientHelp.Sample("minecraft:stone_bricks", 0x808080, 0.24),
                new GradientHelp.Sample("minecraft:cobblestone", 0x777777, 0.39));
        GradientHelp.Sample eyedropped = new GradientHelp.Sample("minecraft:end_stone", 0xE0D88B, 0.20);
        List<GradientHelp.Match> normal = GradientHelp.rank(0x858585, 0.2, 80, nearby, 8);
        assert normal.size() == 8;
        assert normal.stream().noneMatch(item -> item.id().equals("minecraft:end_stone"));

        // Eyedropper source overrides natural-category filtering: the exact
        // eligible source is always shown first, then seven closest alternatives.
        List<GradientHelp.Match> pinned = GradientHelp.rankWithPinned(
                0x858585, 0.2, 80, nearby, eyedropped, 8);
        assert pinned.size() == 8;
        assert pinned.get(0).id().equals("minecraft:end_stone");
        assert pinned.stream().distinct().count() == 8;
        assert pinned.stream().map(GradientHelp.Match::id).distinct().count() == 8;
        assert pinned.get(1).id().equals(normal.get(0).id());

        // If the sampled block was also an ordinary match, it must not duplicate.
        List<GradientHelp.Match> alreadyMatching = GradientHelp.rankWithPinned(
                0x858585, 0.2, 80, nearby, nearby.get(1), 8);
        assert alreadyMatching.size() == 8;
        assert alreadyMatching.get(0).id().equals("minecraft:andesite");
        assert alreadyMatching.stream().map(GradientHelp.Match::id).distinct().count() == 8;
        assert GradientHelp.rankWithPinned(0x858585, 0.2, 80, nearby, eyedropped, 0).isEmpty();
        assert GradientHelp.rankWithPinned(0x858585, 0.2, 80, nearby, null, 8).equals(normal);
        System.out.println("GradientHelpPinnedTest OK");
    }
}
