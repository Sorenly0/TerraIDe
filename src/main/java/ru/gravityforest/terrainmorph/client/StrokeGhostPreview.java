package ru.gravityforest.terrainmorph.client;

import java.util.List;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import ru.gravityforest.terrainmorph.core.BrushStrokeSilhouette;

/** Lightweight boundary-only preview of the complete pending stroke. */
public final class StrokeGhostPreview {
    private StrokeGhostPreview() { }
    private static final BrushStrokeSilhouette SILHOUETTE = new BrushStrokeSilhouette();
    private static ClientWorld currentWorld;
    private static boolean nextStartsRun=true;
    private static long lastBuild;
    private static List<BrushStrokeSilhouette.Segment> cached=List.of();
    private static final long BUILD_PERIOD_NS=45_000_000L;

    public static void clear() {
        SILHOUETTE.clear();
        currentWorld=null;
        nextStartsRun=true;
        cached=List.of();
        lastBuild=0;
    }

    public static void breakPath() {nextStartsRun=true;}
    public static boolean active() {return SILHOUETTE.active();}
    public static int previewSections() {return SILHOUETTE.runCount();}

    public static List<BrushStrokeSilhouette.Segment> outline() {
        long now=System.nanoTime();
        if(now-lastBuild>=BUILD_PERIOD_NS || lastBuild==0) {
            cached=SILHOUETTE.outline();
            lastBuild=now;
        }
        return cached;
    }

    public static boolean append(ClientWorld world,BlockPos pos,Direction face) {
        if(world==null || pos==null || face==null || TerrainMorphScreen.biomeMode()) return false;
        if(currentWorld!=world) {clear();currentWorld=world;}
        int axis=face.getAxis()==Direction.Axis.X?0:face.getAxis()==Direction.Axis.Y?1:2;
        int sign=face.getOffsetX()+face.getOffsetY()+face.getOffsetZ();
        boolean added=SILHOUETTE.append(pos.getX(),pos.getY(),pos.getZ(),axis,sign,nextStartsRun,
                TerrainMorphScreen.brushShape(),TerrainMorphScreen.radius(),TerrainMorphScreen.brushHeight());
        nextStartsRun=false;
        return added;
    }
}
