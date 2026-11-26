package ru.gravityforest.terrainmorph.core;

public final class BrushLayerExtentTest {
    public static void main(String[] args) {
        long checks=0;
        for(String shape:new String[]{"circle","oval","square","rectangle","diamond"}) {
            for(int radius=1;radius<=16;radius++)for(int secondary=1;secondary<=16;secondary++){
                int vertical=BrushVolume.halfV(shape,radius,secondary);
                for(int normal=-radius;normal<=radius;normal++){
                    int extent=BrushVolume.layerExtent(shape,radius,secondary,normal);
                    if(extent<0 || extent>Math.max(radius,vertical))
                        throw new AssertionError("Invalid extent: "+shape);
                    for(int u=-radius;u<=radius;u++)for(int v=-vertical;v<=vertical;v++){
                        if(BrushVolume.contains(shape,u,v,normal,radius,secondary)
                                && (Math.abs(u)>extent || Math.abs(v)>extent))
                            throw new AssertionError("Clipped voxel: "+shape+" "+radius+" "+secondary+" "+normal+" "+u+" "+v);
                        checks++;
                    }
                }
            }
        }
        System.out.println("PASS "+checks+" 3D layer extents checked against every voxel");
    }
}
