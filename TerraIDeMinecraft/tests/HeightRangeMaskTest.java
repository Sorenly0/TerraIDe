import ru.gravityforest.terrainmorph.core.HeightRangeMask;
import ru.gravityforest.terrainmorph.core.BrushSweptVolume;
public class HeightRangeMaskTest {
    public static void main(String[] args) {
        int checked=0;
        for(int y=-1024;y<1024;y++) {
            if(!HeightRangeMask.allows(false, 20, 40, y))throw new AssertionError("Disabled mask denied " + y);
            if(HeightRangeMask.allows(true, 20, 40, y)!=(y>=20&&y<=40))
                throw new AssertionError("Enabled mask wrong at " + y);
            checked++;
        }
        BrushSweptVolume swept = new BrushSweptVolume();
        if(!swept.addStamp(0, 40, 0, 'Y', 1, "square", 4, 4, 39, 42))
            throw new AssertionError("Clipped stroke rejected");
        if(swept.size()==0)throw new AssertionError("Clipped stroke has no voxels");
        for(BrushSweptVolume.Face face:swept.surface()) {
            int y=face.voxel().y();
            if(y<39||y>42)throw new AssertionError("Ghost voxel outside Y range: "+y);
            checked++;
        }
        System.out.println("PASS " + checked + " Y-mask rules and phantom clipping checks");
    }
}
