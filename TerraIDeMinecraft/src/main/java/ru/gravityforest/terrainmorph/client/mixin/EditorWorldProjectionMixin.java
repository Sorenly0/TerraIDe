package ru.gravityforest.terrainmorph.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.gravityforest.terrainmorph.client.EditorViewport;
import ru.gravityforest.terrainmorph.client.EditorViewportTransform;
import ru.gravityforest.terrainmorph.client.EditorViewportProjection;
import ru.gravityforest.terrainmorph.client.EditorWorldViewportTarget;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen;

@Mixin(GameRenderer.class)
public abstract class EditorWorldProjectionMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void terraide$updateEditorCamera(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != null && client.currentScreen instanceof TerrainMorphScreen screen) {
            screen.updateCameraForWorldFrame();
        }
    }

    @Inject(method = "getProjectionMatrix", at = @At("RETURN"), cancellable = true)
    private void terraide$viewportProjection(float tickDelta, CallbackInfoReturnable<Matrix4f> ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || !(client.currentScreen instanceof TerrainMorphScreen)) return;
        int width = client.getWindow().getScaledWidth();
        int height = client.getWindow().getScaledHeight();
        if (width <= 0 || height <= 0) return;
        EditorViewport.Area area = EditorViewport.area(width, height);
        EditorViewportTransform.Parameters transform = EditorViewportTransform.forArea(area, width, height);

        // Both paths must use the exact same symmetric perspective: otherwise
        // toggling Ctrl+F8 shifts the horizon and the block-picking ray.
        // Take the aspect from the physical destination rectangle, not from
        // whichever framebuffer the vanilla renderer happened to query.
        int pixelWidth;
        int pixelHeight;
        if (EditorWorldViewportTarget.useViewportGeometry()
                && EditorWorldViewportTarget.renderTargetWidth() > 0) {
            pixelWidth = EditorWorldViewportTarget.renderTargetWidth();
            pixelHeight = EditorWorldViewportTarget.renderTargetHeight();
        } else {
            EditorViewport.PixelArea pixelArea = EditorViewport.pixelArea(
                    width, height, client.getWindow().getFramebufferWidth(),
                    client.getWindow().getFramebufferHeight());
            pixelWidth = pixelArea.width();
            pixelHeight = pixelArea.height();
        }
        Matrix4f corrected = new Matrix4f(ci.getReturnValue());
        corrected.m00(EditorViewportProjection.horizontalScale(corrected.m11(), pixelWidth, pixelHeight));
        if (EditorWorldViewportTarget.isRendering() || EditorWorldViewportTarget.useViewportGeometry()) {
            ci.setReturnValue(corrected);
            return;
        }

        Matrix4f placement = new Matrix4f();
        placement.m00((float) transform.scaleX());
        placement.m11((float) transform.scaleY());
        placement.m30((float) transform.offsetX());
        placement.m31((float) transform.offsetY());
        ci.setReturnValue(placement.mul(corrected));
    }
}
