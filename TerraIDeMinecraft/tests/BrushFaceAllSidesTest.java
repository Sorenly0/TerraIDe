import java.util.List;
import ru.gravityforest.terrainmorph.core.BrushFaceGrid;
import ru.gravityforest.terrainmorph.core.BrushWireframe;

public final class BrushFaceAllSidesTest {
    public static void main(String[] args) {
        int checks=0;
        for(String shape:new String[]{"square","rectangle"})
            for(int r=1;r<=16;r++)for(int h=1;h<=16;h++) {
                List<BrushFaceGrid.Face> faces=BrushFaceGrid.buildFaces(shape,r,h);
                if(faces.size()!=6)throw new AssertionError("Not six faces");
                int halfV=shape.equals("square")?r:h;
                int[] bounds={r,halfV,r};
                for(BrushFaceGrid.Face face:faces) {
                    int a=(face.axis()+1)%3,b=(face.axis()+2)%3;
                    int expected=2*(bounds[a]+bounds[b]);
                    if(face.lines().size()!=expected)throw new AssertionError("Wrong separators: "+face);
                    for(BrushWireframe.Segment segment:face.lines()) {
                        double[] p={segment.a().u(),segment.a().v(),segment.a().n()};
                        double[] q={segment.b().u(),segment.b().v(),segment.b().n()};
                        double plane=face.sign()*(bounds[face.axis()]+0.506);
                        if(Math.abs(p[face.axis()]-plane)>1e-8 || Math.abs(q[face.axis()]-plane)>1e-8)
                            throw new AssertionError("Grid extends off its own side");
                        int changing=0;
                        for(int d=0;d<3;d++) if(Math.abs(p[d]-q[d])>1e-8)changing++;
                        if(changing!=1)throw new AssertionError("Diagonal grid line");
                        checks++;
                    }
                }
            }
        System.out.println("PASS: "+checks+" grid separators on all six cube faces");
    }
}
