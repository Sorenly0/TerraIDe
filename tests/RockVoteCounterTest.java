import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.RockVoteCounter;

public final class RockVoteCounterTest {
    public static void main(String[] args) {
        RockVoteCounter counter = new RockVoteCounter();
        String[] rocks = {"minecraft:stone","minecraft:deepslate","minecraft:tuff",
                "minecraft:granite","minecraft:andesite","minecraft:basalt","mod:rock"};
        Random random = new Random(39139);
        for (int t = 0; t < 120_000; t++) {
            counter.clear();
            Map<String,Integer> original = new HashMap<>();
            int samples = random.nextInt(22);
            for (int i = 0; i < samples; i++) {
                String id = rocks[random.nextInt(rocks.length)];
                counter.accept(id);
                original.merge(id,1,Integer::sum);
            }
            String expected = original.entrySet().stream().sorted((a,b)->{
                int cmp=Integer.compare(b.getValue(),a.getValue());
                return cmp!=0 ? cmp : a.getKey().compareTo(b.getKey());
            }).map(Map.Entry::getKey).findFirst().orElse("minecraft:stone");
            if (!expected.equals(counter.winnerOr("minecraft:stone")))
                throw new AssertionError("different dominant rock: " + expected);
        }
        counter.clear();
        if (!"fallback".equals(counter.winnerOr("fallback")))
            throw new AssertionError("reset did not clear votes");
        System.out.println("RockVoteCounterTest OK (120,000 randomized observations)");
    }
}
