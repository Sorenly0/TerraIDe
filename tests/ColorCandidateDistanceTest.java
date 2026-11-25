import java.util.Random;
import ru.gravityforest.terrainmorph.core.ColorCandidateDistance;

public final class ColorCandidateDistanceTest {
    public static void main(String[] args) {
        Random random = new Random(7025);
        for (int trial = 0; trial < 5000; trial++) {
            double bestOld = Double.POSITIVE_INFINITY;
            double bestNew = Double.POSITIVE_INFINITY;
            int winnerOld = -1, winnerNew = -1;
            double previous = random.nextDouble();
            for (int i = 0; i < 100; i++) {
                boolean source = random.nextInt(10) == 0;
                double distance = random.nextInt(5) == 0 ? previous + (random.nextDouble() - 0.5) * 4e-7
                        : random.nextDouble() * 1.5;
                distance = Math.max(0, distance);
                // Original implementation evaluates every sqrt before the comparison.
                double squared = distance * distance;
                double candidate = Math.sqrt(squared);
                if (candidate < bestOld - 1e-7 || (Math.abs(candidate - bestOld) < 1e-7 && source)) {
                    bestOld = candidate;
                    winnerOld = i;
                }
                if (ColorCandidateDistance.couldImprove(squared, bestNew, source)
                        && ColorCandidateDistance.better(candidate, bestNew, source)) {
                    bestNew = candidate;
                    winnerNew = i;
                }
                previous = candidate;
            }
            if (winnerOld != winnerNew) throw new AssertionError("Candidate tie behavior changed");
        }
        System.out.println("ColorCandidateDistanceTest OK");
    }
}
