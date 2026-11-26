package ru.gravityforest.terrainmorph.core;

/** A full preview section must not prevent further brush points from being recorded. */
public final class BrushSweptSectionsTest {
    public static void main(String[] args) {
        BrushSweptVolume first = new BrushSweptVolume();
        int x=0;
        for (; x<400; x++) {
            if (!first.addStamp(x,40,10,'Z',1,"square",8,8)) break;
        }
        if (x==400 || x<10) throw new AssertionError("Expected to hit the per-section voxel budget");
        BrushSweptVolume second = new BrushSweptVolume();
        if (!second.addStamp(x,40,10,'Z',1,"square",8,8))
            throw new AssertionError("New section must accept a valid stamp after the prior section fills");
        if (!first.contains(new BrushSweptVolume.Voxel(0,40,10)))
            throw new AssertionError("First section lost its coordinates");
        if (!second.contains(new BrushSweptVolume.Voxel(x,40,10)))
            throw new AssertionError("Second section failed to capture the next stroke segment");
        if (second.surface().isEmpty()) throw new AssertionError("Second section has no drawable shell");
        System.out.println("PASS segmented swept-volume continuation after "+x+" stamps; first="+first.size()+" second="+second.size());
    }
}
