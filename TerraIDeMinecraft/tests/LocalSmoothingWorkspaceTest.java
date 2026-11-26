import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.LocalSmoothingPalette;
import ru.gravityforest.terrainmorph.core.RgbFilter;

/** Old ID-deduplication and per-cell allocations vs. a single layer workspace. */
public final class LocalSmoothingWorkspaceTest {
    public static void main(String[] args) {
        Random random = new Random(73636);
        LocalSmoothingPalette.CandidateWorkspace<String> cache = new LocalSmoothingPalette.CandidateWorkspace<>();
        Map<String,String> lookup = new HashMap<>();
        for (int i=0;i<15;i++) if (i%3!=0) lookup.put("material"+i,"candidate"+(i/2));
        for (int t=0;t<250;t++) {
            int w=1+random.nextInt(28),h=1+random.nextInt(28);
            int[][] colors=new int[h][w], heights=new int[h][w];
            String[][] ids=new String[h][w];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++) {
                colors[y][x]=random.nextInt(8)==0?-1:0x505050;
                heights[y][x]=random.nextInt(16);
                int id=random.nextInt(19);
                ids[y][x]=id>=15 ? (id==15 ? null : " ") : "material"+id;
            }
            RgbFilter.Grid grid = new RgbFilter.Grid(colors,heights);
            int radius=1+random.nextInt(3),slope=random.nextInt(6);
            boolean square=random.nextBoolean();
            for(int y=0;y<h;y++)for(int x=0;x<w;x++) {
                List<String> names=LocalSmoothingPalette.observedMaterials(grid,ids,y,x,radius,slope,square);
                List<String> old=new ArrayList<>();
                for(String name:names) {
                    String value=lookup.get(name);
                    if(value!=null)old.add(value);
                }
                List<String> optimized=cache.candidates(grid,ids,y,x,radius,slope,square,lookup);
                if(!old.equals(optimized))throw new AssertionError("Mismatch at "+t+":"+y+":"+x);
            }
        }
        // The workspace must not return candidates from the preceding cell.
        RgbFilter.Grid grid = new RgbFilter.Grid(new int[][] {{1,-1}},new int[][] {{0,0}});
        String[][] ids={{"material2","material4"}};
        List<String> a=cache.candidates(grid,ids,0,0,1,0,true,lookup);
        if (!a.equals(List.of("candidate1")))throw new AssertionError("Reuse valid cell");
        List<String> b=cache.candidates(grid,ids,0,1,1,0,true,lookup);
        if (!b.isEmpty())throw new AssertionError("Reuse invalid cell");
        // A lookup returning the same candidate for distinct IDs keeps the old duplicates.
        Map<String,String> alias = Map.of("material2","same","material4","same");
        RgbFilter.Grid full=new RgbFilter.Grid(new int[][] {{1,2}},new int[][] {{0,0}});
        if (!cache.candidates(full,ids,0,0,1,0,true,alias).equals(Arrays.asList("same","same")))
            throw new AssertionError("Distinct identifiers should not collapse");
        System.out.println("LocalSmoothingWorkspaceTest OK");
    }
}
