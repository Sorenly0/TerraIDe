import java.util.ArrayList;
import java.util.List;
import ru.gravityforest.terrainmorph.core.GradientLimit;
import ru.gravityforest.terrainmorph.core.GradientWeights;
import ru.gravityforest.terrainmorph.core.GradientImport;
import ru.gravityforest.terrainmorph.core.GradientPalette;

public class GradientLimitTest {
    public static void main(String[] args) {
        int[] expected = {24,32,48,64,96,24};
        int current = GradientLimit.DEFAULT;
        for (int i=1;i<expected.length;i++) {
            current = GradientLimit.next(current);
            assert current == expected[i];
        }
        assert GradientLimit.restore(17) == 24;
        assert GradientLimit.restore(96) == 96;
        assert !GradientLimit.valid(100);

        List<String> ids = new ArrayList<>();
        for(int i=0;i<96;i++) ids.add("block_" + i);
        List<String> stops = new ArrayList<>();
        for(int i=0;i<96;i++) stops = GradientPalette.add(stops,ids.get(i),96);
        assert stops.size()==96;
        assert GradientPalette.add(stops,"other",96).size()==96;
        assert GradientPalette.add(stops,"existing",24).size()==96;
        GradientImport.Result imported=GradientImport.importStops(List.of(),List.of(),ids,"append",96);
        assert imported.stops().size()==96;
        assert imported.weights().size()==96;
        assert imported.weights().stream().mapToInt(Integer::intValue).sum()==100;
        GradientImport.Result capped=GradientImport.importStops(List.of(),List.of(),ids,"append",24);
        assert capped.stops().size()==24;
        assert GradientWeights.normalize(ids,new ArrayList<>(java.util.Collections.nCopies(96,1))).size()==96;
        System.out.println("GradientLimitTest OK");
    }
}
