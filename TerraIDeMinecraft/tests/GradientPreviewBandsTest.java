import java.util.List;
import ru.gravityforest.terrainmorph.core.GradientPreviewBands;

public final class GradientPreviewBandsTest {
    public static void main(String[] args) {
        int[] bands=GradientPreviewBands.indices(List.of(1,1,91,1,1,1,1,3),64);
        boolean[] seen=new boolean[8];
        int previous=0;
        for(int index:bands) {
            assert index>=previous : "Preview must proceed from first material to last";
            previous=index;
            seen[index]=true;
        }
        for(int i=0;i<8;i++)assert seen[i] : "Missing material " + i;

        int[] withDisabled=GradientPreviewBands.indices(List.of(50,0,50),24);
        assert withDisabled[0]==0 && withDisabled[23]==2;
        for(int i:withDisabled)assert i!=1 : "Disabled material should not be shown";

        int[] equal=GradientPreviewBands.indices(List.of(25,25,25,25),40);
        assert equal[0]==0 && equal[10]==1 && equal[20]==2 && equal[30]==3;
        assert GradientPreviewBands.indices(List.of(),30).length==0;
        System.out.println("GradientPreviewBandsTest OK");
    }
}
