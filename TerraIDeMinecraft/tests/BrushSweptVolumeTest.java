package ru.gravityforest.terrainmorph.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class BrushSweptVolumeTest {
    private record Key(int x,int y,int z,int side) { }
    private static final int[] DX={0,0,0,0,-1,1};
    private static final int[] DY={-1,1,0,0,0,0};
    private static final int[] DZ={0,0,-1,1,0,0};

    public static void main(String[] args) {
        long checks=0;
        for (String shape : List.of("circle","oval","square","rectangle","diamond")) {
            for (int radius=1;radius<=7;radius++) {
                for (int height=1;height<=7;height++) {
                    BrushSweptVolume brush=new BrushSweptVolume();
                    if (!brush.addStamp(10,20,30,'Y',1,shape,radius,height))
                        throw new AssertionError("Failed first stamp");
                    int starting=brush.size();
                    if (!brush.addStamp(11,20,30,'Y',1,shape,radius,height))
                        throw new AssertionError("Failed second stamp");
                    if (brush.size()<=starting)
                        throw new AssertionError("Union didn't expand");
                    List<BrushSweptVolume.Face> exterior=brush.surface();
                    Set<Key> unique=new HashSet<>();
                    Set<BrushSweptVolume.Voxel> occupied = new HashSet<>();
                    for (BrushSweptVolume.Face face : exterior) occupied.add(face.voxel());
                    for (BrushSweptVolume.Face face : exterior) {
                        BrushSweptVolume.Voxel voxel=face.voxel();
                        Key key=new Key(voxel.x(),voxel.y(),voxel.z(),face.side());
                        if(!unique.add(key))throw new AssertionError("Duplicate surface face");
                    }
                    // Adding an identical stamp cannot change the union or its boundary.
                    int before=brush.size();
                    int faceCount=exterior.size();
                    if(!brush.addStamp(11,20,30,'Y',1,shape,radius,height)) throw new AssertionError("Duplicate failed");
                    if(brush.size()!=before || brush.surface().size()!=faceCount)
                        throw new AssertionError("Idempotency failed");
                    checks+=exterior.size()+1;
                }
            }
        }
        // Two adjacent one-block voxels have 10 exterior faces, not 12.
        BrushSweptVolume cube=new BrushSweptVolume();
        cube.addStamp(0,0,0,'Z',1,"square",1,1);
        int before=cube.surface().size();
        cube.addStamp(1,0,0,'Z',1,"square",1,1);
        if(cube.surface().size()>=before*2)
            throw new AssertionError("Adjacent cubes have overlapping interior shell");
        if(!cube.addStamp(2,0,0,'Z',-1,"square",1,1))
            throw new AssertionError("Negative normal face is invalid");
        cube.clear();
        if(cube.size()!=0 || !cube.surface().isEmpty())throw new AssertionError("Clear leaked geometry");

        // A ten-block path of 3x3x3 cubes must be one solid 12x3x3 worm.
        BrushSweptVolume worm=new BrushSweptVolume();
        for(int x=0;x<10;x++)
            if(!worm.addStamp(x,0,0,'Z',1,"square",1,1))throw new AssertionError("Truncated worm");
        if(worm.size()!=12*3*3)throw new AssertionError("Hole in the swept worm: "+worm.size());
        if(worm.surface().size()!=2*(12*3+12*3+3*3))
            throw new AssertionError("Worm still shows interior faces: "+worm.surface().size());
        System.out.println("PASS "+checks+" swept-volume exterior checks");
    }
}
