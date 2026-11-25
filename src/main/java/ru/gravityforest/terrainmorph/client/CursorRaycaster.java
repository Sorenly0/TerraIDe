package ru.gravityforest.terrainmorph.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;
import org.joml.Matrix4f;
import ru.gravityforest.terrainmorph.client.mixin.GameRendererProjectionAccessor;


public final class CursorRaycaster {
    private CursorRaycaster() { }

    public static BlockHitResult pick(MinecraftClient client, double mouseX, double mouseY, int reach) {
        if (client.world == null || client.player == null) return null;
        int width = client.getWindow().getScaledWidth();
        int height = client.getWindow().getScaledHeight();
        if (!EditorLayout.overWorld(mouseX, mouseY, width, height)) return null;
        Camera camera = client.gameRenderer.getCamera();
        if (!camera.isReady()) return null;

        
        
        Matrix4f projection = ((GameRendererProjectionAccessor)client.gameRenderer)
                .terrainmorph$getProjectionMatrix(1.0f);
        EditorViewport.Area area = EditorViewport.area(width, height);
        boolean separateTarget = EditorWorldViewportTarget.useViewportGeometry();
        float ndcX = separateTarget ? EditorViewportRay.localX(mouseX, area)
                : EditorViewportRay.ndcX(mouseX, width);
        float ndcY = separateTarget ? EditorViewportRay.localY(mouseY, area)
                : EditorViewportRay.ndcY(mouseY, height);
        // getProjectionMatrix() already applies the viewport aspect correction.
        // A second correction here narrows the ray fan and makes the brush
        // appear stuck close to the central gameplay crosshair.
        Vector3f direction = new Matrix4f(projection).invert()
                .transformProject(new Vector3f(ndcX,ndcY,1.0f))
                .normalize().rotate(camera.getRotation()).normalize();
        Vec3d start = camera.getPos();
        Vec3d ray = new Vec3d(direction.x(),direction.y(),direction.z());
        Vec3d forward;
        org.joml.Vector3f forward3 = new org.joml.Vector3f(0,0,-1).rotate(camera.getRotation());
        forward = new Vec3d(forward3.x(),forward3.y(),forward3.z());
        
        
        double forwardCosine = ray.dotProduct(forward);
        if (forwardCosine <= 0.025) return null;
        double rayLength = CursorRayMath.rayLengthForDepth(reach,forwardCosine,768.0);
        if (rayLength <= 0) return null;
        Vec3d end = start.add(ray.multiply(rayLength));
        HitResult result = client.world.raycast(new RaycastContext(start, end,
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, client.player));
        return result instanceof BlockHitResult block && result.getType() == HitResult.Type.BLOCK ? block : null;
    }
}
