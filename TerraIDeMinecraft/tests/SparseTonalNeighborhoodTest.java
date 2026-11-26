import java.util.Random;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;

/** Keep tonal color at every selected cell bit-for-bit identical to a full pass. */
public final class SparseTonalNeighborhoodTest {
    public static void main(String[] args) {
        Random random = new Random(747002);
        int checked=0;
        for(int run=0;run<260;run++) {
            int h=1+random.nextInt(19), w=1+random.nextInt(19);
            int[][] colors=new int[h][w], heights=new int[h][w];
            String[][] families=new String[h][w];
            boolean[][] selected=new boolean[h][w];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++) {
                colors[y][x]=random.nextInt(8)==0?-1:random.nextInt(0x1000000);
                heights[y][x]=random.nextInt(25)-12;
                families[y][x]=random.nextInt(8)==0?null:"family"+random.nextInt(5);
                selected[y][x]=random.nextInt(5)==0;
            }
            RgbFilter.Grid grid = new RgbFilter.Grid(colors,heights);
            int radius=random.nextInt(4),slope=random.nextInt(9),strength=random.nextInt(101);
            boolean square=random.nextBoolean();
            for(TonalNeighborhood.Mode mode:TonalNeighborhood.Mode.values()) {
                int[][] expected=TonalNeighborhood.apply(grid,families,mode,radius,slope,strength,square);
                int[][] actual=TonalNeighborhood.applySelected(grid,families,mode,radius,slope,strength,square,selected);
                for(int y=0;y<h;y++)for(int x=0;x<w;x++) {
                    if(selected[y][x] && colors[y][x]>=0) {
                        checked++;
                        if(expected[y][x]!=actual[y][x]) throw new AssertionError(
                                "Mismatch run "+run+" at "+x+","+y+" mode="+mode+
                                        " radius="+radius+" square="+square+
                                        " expected="+expected[y][x]+" actual="+actual[y][x]);
                    } else if(actual[y][x]!=colors[y][x]) throw new AssertionError("Unselected tonal cell changed");
                }
            }
        }
        if(checked<3000)throw new AssertionError("Low coverage "+checked);
        System.out.println("SparseTonalNeighborhoodTest OK ("+checked+" selected comparisons)");
    }
}
