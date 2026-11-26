import ru.gravityforest.terrainmorph.core.SurfaceSamplePolicy;

public final class SurfaceSamplePolicyTest {
    public static void main(String[] args) {
        if(!SurfaceSamplePolicy.includeSample(true,false))throw new AssertionError();
        if(SurfaceSamplePolicy.includeSample(false,false))throw new AssertionError();
        if(!SurfaceSamplePolicy.includeSample(false,true))throw new AssertionError();
        if(!SurfaceSamplePolicy.canPaint(true) || SurfaceSamplePolicy.canPaint(false))
            throw new AssertionError("Buried blocks must not be overwritten");
        if(SurfaceSamplePolicy.blendColor(0x000000,0xFFFFFF)!=0x3F3F3F)
            throw new AssertionError("Internal sample blending");
        if(!SurfaceSamplePolicy.brushSurface(true,false))throw new AssertionError("Solid cubes must be paintable");
        if(!SurfaceSamplePolicy.brushSurface(false,true))throw new AssertionError("Transparent leaves must be paintable");
        if(SurfaceSamplePolicy.brushSurface(false,false))throw new AssertionError("Air must not be paintable");
        if(SurfaceSamplePolicy.openNeighbor(false,true,true))
            throw new AssertionError("Leaves inside a canopy must not be treated as air");
        if(SurfaceSamplePolicy.openNeighbor(true,false,true))
            throw new AssertionError("Solid block faces must be closed");
        if(SurfaceSamplePolicy.openNeighbor(false,false,false))
            throw new AssertionError("Fluids must not create paintable surface openings");
        if(!SurfaceSamplePolicy.openNeighbor(false,false,true))
            throw new AssertionError("Exposed outer leaf faces must be paintable");
        System.out.println("PASS: surface-only default, inner samples, foliage brush geometry");
    }
}
