import ru.gravityforest.terrainmorph.core.NatureStampSpacing;
import java.util.ArrayList;
import java.util.List;

public final class NatureStampSpacingTest {
    public static void main(String[] args) {
        for(int radius=1;radius<=16;radius++) {
            int step=NatureStampSpacing.step(radius);
            if(step<1 || step>4)throw new AssertionError("Invalid spacing");
            if(radius<8 && step!=1)throw new AssertionError("Small brushes must remain exact");
            if(step>1 && step>radius/4)throw new AssertionError("Spacing is too coarse");
        }
        List<NatureStampSpacing.Point> line=new ArrayList<>();
        for(int i=0;i<4096;i++)line.add(new NatureStampSpacing.Point(i,64,0,1));
        List<Integer> reduced=NatureStampSpacing.keepIndices(line,16);
        if(reduced.get(0)!=0 || reduced.get(reduced.size()-1)!=4095)
            throw new AssertionError("Endpoints were discarded");
        if(reduced.size()>=1500 || reduced.size()<=900)
            throw new AssertionError("Straight line was not reduced properly: "+reduced.size());
        if(NatureStampSpacing.keepIndices(line,4).size()!=4096)
            throw new AssertionError("Small brush stamps were lost");
        List<NatureStampSpacing.Point> corner=List.of(
                new NatureStampSpacing.Point(0,0,0,0),
                new NatureStampSpacing.Point(1,0,0,0),
                new NatureStampSpacing.Point(2,0,0,0),
                new NatureStampSpacing.Point(2,0,1,0),
                new NatureStampSpacing.Point(2,0,2,0),
                new NatureStampSpacing.Point(2,0,3,0));
        if(!NatureStampSpacing.keepIndices(corner,16).contains(2))
            throw new AssertionError("Turn corner must be retained");
        List<NatureStampSpacing.Point> disjoint=List.of(
                new NatureStampSpacing.Point(0,0,0,0),
                new NatureStampSpacing.Point(1,0,0,0),
                new NatureStampSpacing.Point(90,0,0,0),
                new NatureStampSpacing.Point(91,0,0,0));
        List<Integer> segments=NatureStampSpacing.keepIndices(disjoint,16);
        if(!segments.contains(1)||!segments.contains(2))
            throw new AssertionError("Disjoint endpoints were discarded");
        System.out.println("NatureStampSpacingTest passed");
    }
}
