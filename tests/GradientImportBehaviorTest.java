import java.util.List;
import ru.gravityforest.terrainmorph.core.GradientImport;

public final class GradientImportBehaviorTest {
    public static void main(String[] args) {
        List<String> old=List.of("minecraft:stone","minecraft:calcite","minecraft:amethyst_block");
        List<Integer> weights=List.of(40,35,25);
        List<String> recommended=List.of("minecraft:calcite","minecraft:amethyst_block");
        GradientImport.Result replaced=GradientImport.importStops(old,weights,recommended,"replace",24);
        if(!replaced.stops().equals(recommended))
            throw new AssertionError("Replace must retain recommended blocks even when already selected");
        if(replaced.weights().size()!=2 || replaced.weights().stream().mapToInt(Integer::intValue).sum()!=100)
            throw new AssertionError("Replace must normalize weights");
        GradientImport.Result appended=GradientImport.importStops(old,weights,recommended,"append",24);
        if(appended.stops().size()!=3)
            throw new AssertionError("Append must deduplicate instead of unexpectedly replacing the palette");
        GradientImport.Result emptied=GradientImport.importStops(old,weights,List.of(),"replace",24);
        if(!emptied.stops().isEmpty())
            throw new AssertionError("Explicit replace with empty recommendations must clear the palette");
        System.out.println("GradientImportBehaviorTest: OK");
    }
}
