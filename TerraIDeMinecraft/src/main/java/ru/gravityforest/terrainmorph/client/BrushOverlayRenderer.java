package ru.gravityforest.terrainmorph.client;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import java.util.List;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ru.gravityforest.terrainmorph.core.BrushFootprint;
import ru.gravityforest.terrainmorph.core.BrushWireframe;
import ru.gravityforest.terrainmorph.core.BrushFaceGrid;
import ru.gravityforest.terrainmorph.core.BrushStrokeSilhouette;
import ru.gravityforest.terrainmorph.core.NatureBrush;

public final class BrushOverlayRenderer {
    private BrushOverlayRenderer() { }

    private record Preview(ClientWorld world, BlockPos anchor, Direction face, int radius,
                           String shape, int secondRadius, Vec3d hitPoint) { }

    private static volatile Preview preview;
    private static Preview lastFootprint;
    private static List<BrushWireframe.Segment> cachedWireframe=List.of();
    private static List<BrushFaceGrid.Face> cachedFaceGrids=List.of();
    private static List<WorldColorPreview.Cell> colorCells=List.of();
    private static BlockPos lastSampledPos;
    private static Direction lastSampledFace;
    private static String lastSampledKey="";
    private static long lastSampledTime;

    public static void clearHover() {
        preview=null;
        colorCells=List.of();
        lastSampledPos=null;
    }

    public static void clear() {
        preview=null;lastFootprint=null;cachedWireframe=List.of();cachedFaceGrids=List.of();
        colorCells=List.of();lastSampledPos=null;lastSampledFace=null;lastSampledTime=0;
        lastSampledKey="";
    }

    public static void sample(MinecraftClient client, BlockHitResult hit, boolean painting) {
        if(client.world==null || !(client.currentScreen instanceof TerrainMorphScreen)) {
            clear();return;
        }
        if(preview==null || preview.world()!=client.world) lastSampledPos=null;
        preview=new Preview(client.world,hit.getBlockPos().toImmutable(),hit.getSide(),TerrainMorphScreen.radius(),
                TerrainMorphScreen.brushShape(),TerrainMorphScreen.brushHeight(),hit.getPos());
        String tool=TerrainMorphScreen.previewTool();
        // While dragging, render() shows only the outline. Invalidate the
        // sample so the first hover after release always sees the live world.
        if(StrokeGhostPreview.active() || TerrainMorphScreen.biomeMode() || !TerrainMorphScreen.previewEnabled()
                || (!"gradient_brush".equals(tool) && !NatureBrush.isNatureTool(tool))) {
            colorCells=List.of();lastSampledPos=null;return;
        }
        String key=TerrainMorphScreen.previewKey();
        long now=System.nanoTime();
        if(!hit.getBlockPos().equals(lastSampledPos) || hit.getSide()!=lastSampledFace
                || !key.equals(lastSampledKey) || now-lastSampledTime>=300_000_000L) {
            lastSampledPos=hit.getBlockPos().toImmutable();lastSampledFace=hit.getSide();
            lastSampledKey=key;lastSampledTime=now;
            long start=EditorRenderMetrics.isEnabled()?System.nanoTime():0L;
            colorCells=WorldColorPreview.collect(client.world,hit);
            if(start!=0L)EditorRenderMetrics.recordSample(System.nanoTime()-start);
        }
    }

    public static int predictedSurfaceCount() { return colorCells.size(); }

    public static void render(WorldRenderContext context) {
        Preview target=preview;
        MinecraftClient client=MinecraftClient.getInstance();
        if(!(client.currentScreen instanceof TerrainMorphScreen)
                || context.consumers()==null || context.matrices()==null)return;
        boolean ghostActive=StrokeGhostPreview.active();
        if(target==null && !ghostActive)return;
        if(target!=null && client.world!=target.world())return;
        long start=EditorRenderMetrics.isEnabled()?System.nanoTime():0L;
        draw(context,client,target,ghostActive);
        if(start!=0L)EditorRenderMetrics.recordBrush(System.nanoTime()-start);
    }

    private static void draw(WorldRenderContext context,MinecraftClient client,Preview target,boolean ghostActive) {
        if(target!=null && !sameFootprint(target,lastFootprint)) {
            cachedWireframe=BrushWireframe.build(target.shape(),target.radius(),target.secondRadius());
            cachedFaceGrids=BrushFaceGrid.buildFaces(target.shape(),target.radius(),target.secondRadius());
            lastFootprint=target;
        }

        MatrixStack matrices=context.matrices();
        Matrix4f transform=matrices.peek().getPositionMatrix();
        Vec3d camera=client.gameRenderer.getCamera().getPos();
        if (!ghostActive && !colorCells.isEmpty()) {
            VertexConsumer filled=context.consumers().getBuffer(RenderLayer.getDebugFilledBox());
            boolean coverage=TerrainMorphScreen.previewCoverage();
            for(WorldColorPreview.Cell cell:colorCells) {
                int rgb=cell.rgb();
                int red=coverage?63:(rgb>>16)&255;
                int green=coverage?207:(rgb>>8)&255;
                int blue=coverage?171:rgb&255;
                // Use the block coordinates directly; do not allocate Vec3d per cell.
                quad(filled,transform,camera,cell.pos(),cell.face(),0.506,
                        -0.48,-0.48,0.48,-0.48,0.48,0.48,-0.48,0.48,
                        red,green,blue,coverage?92:142);
            }
        }
        if (ghostActive) {
            // Union of exposed footprint boundaries only, no connecting rails,
            // intermediate rings or translucent per-voxel geometry.
            VertexConsumer guide=context.consumers().getBuffer(RenderLayer.getLines());
            for (BrushStrokeSilhouette.Segment edge : StrokeGhostPreview.outline()) {
                BrushStrokeSilhouette.Point a=edge.a(), b=edge.b();
                // Every segment is axis-aligned and ordered by increasing coordinate.
                float dx=b.x()>a.x()?1:0,dy=b.y()>a.y()?1:0,dz=b.z()>a.z()?1:0;
                // Keep ghost lines allocation-free during rendering.
                guide.vertex(transform,(float)(a.x()-camera.x),(float)(a.y()-camera.y),
                        (float)(a.z()-camera.z)).color(97,255,194,185).normal(dx,dy,dz);
                guide.vertex(transform,(float)(b.x()-camera.x),(float)(b.y()-camera.y),
                        (float)(b.z()-camera.z)).color(97,255,194,185).normal(dx,dy,dz);
            }
            // The pending stroke is a 2D perimeter, while the brush currently
            // under the cursor still has its original, accurate 3D outline.
        }
        if(target==null)return;
        VertexConsumer lines=context.consumers().getBuffer(RenderLayer.getLines());
        Vec3d origin=Vec3d.ofCenter(target.anchor()).subtract(camera);
        for (BrushWireframe.Segment edge:cachedWireframe)
            renderSegment(lines,transform,origin,target.face(),edge,97,255,194,220);
        // Only the three faces pointing towards the camera receive a fine
        // 1x1 block grid. Back-face grids would clutter the translucent brush.
        Vec3d relative=origin.negate();
        for (BrushFaceGrid.Face grid:cachedFaceGrids) {
            double direction=grid.axis()==0 ? (target.face().getAxis()==Direction.Axis.X?relative.z:relative.x)
                    : grid.axis()==1 ? (target.face().getAxis()==Direction.Axis.Y?relative.z:relative.y)
                    : (target.face().getAxis()==Direction.Axis.X?relative.x
                       :target.face().getAxis()==Direction.Axis.Y?relative.y:relative.z);
            if(direction * grid.sign() <= 0.0)continue;
            for (BrushWireframe.Segment edge:grid.lines())
                renderSegment(lines,transform,origin,target.face(),edge,113,240,202,125);
        }
    }

    private static void renderSegment(VertexConsumer lines,Matrix4f transform,
                                      Vec3d origin,Direction face,BrushWireframe.Segment edge,
                                      int red,int green,int blue,int alpha) {
        BrushWireframe.Point a=edge.a(),b=edge.b();
        double ax,ay,az,bx,by,bz;
        // Primitive-coordinate projection avoids allocating two Vec3d objects
        // for every wireframe line on every rendered frame.
        switch(face.getAxis()) {
            case Y -> {ax=origin.x+a.u();ay=origin.y+a.n();az=origin.z+a.v();
                       bx=origin.x+b.u();by=origin.y+b.n();bz=origin.z+b.v();}
            case Z -> {ax=origin.x+a.u();ay=origin.y+a.v();az=origin.z+a.n();
                       bx=origin.x+b.u();by=origin.y+b.v();bz=origin.z+b.n();}
            case X -> {ax=origin.x+a.n();ay=origin.y+a.v();az=origin.z+a.u();
                       bx=origin.x+b.n();by=origin.y+b.v();bz=origin.z+b.u();}
            default -> {return;}
        }
        // Both the face grid and the outline use increasing axis-aligned edges.
        float dx=bx>ax?1:0,dy=by>ay?1:0,dz=bz>az?1:0;
        lines.vertex(transform,(float)ax,(float)ay,(float)az).color(red,green,blue,alpha).normal(dx,dy,dz);
        lines.vertex(transform,(float)bx,(float)by,(float)bz).color(red,green,blue,alpha).normal(dx,dy,dz);
    }

    private static boolean sameFootprint(Preview current, Preview previous) {
        // Geometry is in local brush coordinates: movement to the next block
        // only translates it, so rebuilding the same mesh would waste CPU.
        return previous!=null && current.radius()==previous.radius()
                && current.secondRadius()==previous.secondRadius()
                && current.shape().equals(previous.shape());
    }

    private static void quad(VertexConsumer consumer,Matrix4f matrix,Vec3d camera,BlockPos block,
                             Direction face,double offset,
                             double u0,double v0,double u1,double v1,
                             double u2,double v2,double u3,double v3,
                             int red,int green,int blue,int alpha) {
        boolean flip=face==Direction.UP || face==Direction.EAST || face==Direction.NORTH;
        double cx=block.getX()+0.5,cy=block.getY()+0.5,cz=block.getZ()+0.5;
        point(consumer,matrix,camera,cx,cy,cz,face,offset,u0,v0,red,green,blue,alpha);
        if(flip) {
            point(consumer,matrix,camera,cx,cy,cz,face,offset,u3,v3,red,green,blue,alpha);
            point(consumer,matrix,camera,cx,cy,cz,face,offset,u2,v2,red,green,blue,alpha);
            point(consumer,matrix,camera,cx,cy,cz,face,offset,u1,v1,red,green,blue,alpha);
        } else {
            point(consumer,matrix,camera,cx,cy,cz,face,offset,u1,v1,red,green,blue,alpha);
            point(consumer,matrix,camera,cx,cy,cz,face,offset,u2,v2,red,green,blue,alpha);
            point(consumer,matrix,camera,cx,cy,cz,face,offset,u3,v3,red,green,blue,alpha);
        }
    }

    private static void point(VertexConsumer consumer,Matrix4f matrix,Vec3d camera,
                              double cx,double cy,double cz,Direction face,double offset,double u,double v,
                              int r,int g,int b,int a) {
        double side=(face==Direction.UP || face==Direction.EAST || face==Direction.SOUTH)?offset:-offset;
        double x,y,z;
        switch(face.getAxis()) {
            case Y -> {x=cx+u;y=cy+side;z=cz+v;}
            case X -> {x=cx+side;y=cy+v;z=cz+u;}
            case Z -> {x=cx+u;y=cy+v;z=cz+side;}
            default -> {return;}
        }
        consumer.vertex(matrix,(float)(x-camera.x),(float)(y-camera.y),(float)(z-camera.z))
                .color(r,g,b,a);
    }
}
