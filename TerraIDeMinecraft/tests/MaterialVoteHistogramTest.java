import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.MaterialVoteHistogram;

public class MaterialVoteHistogramTest {
    private static final class Material {
        final int id;
        Material(int id) { this.id = id; }
    }
    private static final Map<Material,Integer> counts = new HashMap<>();
    private static Material oldWinner(Material[] votes, Material original) {
        counts.clear();
        for (Material material : votes) counts.merge(material,1,Integer::sum);
        Material winner = original;
        int maximum = counts.getOrDefault(original, 0);
        for (Map.Entry<Material,Integer> entry : counts.entrySet()) {
            if (entry.getValue() > maximum) {
                winner = entry.getKey();
                maximum = entry.getValue();
            }
        }
        return winner;
    }
    public static void main(String[] args) {
        MaterialVoteHistogram<Material> reusable = new MaterialVoteHistogram<>();
        Random random = new Random(47388);
        Material[] palette = new Material[60];
        for (int i = 0; i < palette.length; i++) palette[i] = new Material(i);
        for (int test = 0; test < 15000; test++) {
            reusable.clear();
            int distinct = 1 + random.nextInt(52);
            int count = random.nextInt(80);
            Material[] votes = new Material[count];
            for (int i = 0; i < count; i++) {
                votes[i] = palette[random.nextInt(distinct)];
                reusable.add(votes[i]);
            }
            Material original = palette[random.nextInt(distinct)];
            if (reusable.winner(original) != oldWinner(votes,original))
                throw new AssertionError("Changed legacy tie-breaking on trial " + test);
        }
        reusable.clear();
        if (reusable.distinctMaterials() != 0 || reusable.winner(palette[0]) != palette[0])
            throw new AssertionError("Empty histogram");
        System.out.println("MaterialVoteHistogramTest PASS: 15,000 randomized exact-equivalence cases");
    }
}
