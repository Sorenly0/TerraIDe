package ru.gravityforest.terrainmorph.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.gravityforest.terrainmorph.client.EditorFreeCamera;

@Mixin(Camera.class)
public abstract class EditorCameraViewMixin {
    @Shadow protected abstract void setPos(Vec3d pos);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void terraide$applyEditorCamera(CallbackInfo callback) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!EditorFreeCamera.isActive(client)) return;
        Vec3d eye = EditorFreeCamera.eyePosition();
        if (eye == null) return;
        setPos(eye);
        setRotation(EditorFreeCamera.yaw(), EditorFreeCamera.pitch());
    }
}
