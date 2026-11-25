package ru.gravityforest.terrainmorph.client.mixin;

import net.minecraft.client.util.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.gravityforest.terrainmorph.client.EditorWorldViewportTarget;

/** Keep world render pass dimensions aligned with the redirected framebuffer. */
@Mixin(Window.class)
public abstract class EditorWindowFramebufferSizeMixin {
    @Inject(method = "getFramebufferWidth", at = @At("HEAD"), cancellable = true)
    private void terraide$viewportWidth(CallbackInfoReturnable<Integer> callback) {
        int width = EditorWorldViewportTarget.renderingWidth();
        if (width > 0) callback.setReturnValue(width);
    }

    @Inject(method = "getFramebufferHeight", at = @At("HEAD"), cancellable = true)
    private void terraide$viewportHeight(CallbackInfoReturnable<Integer> callback) {
        int height = EditorWorldViewportTarget.renderingHeight();
        if (height > 0) callback.setReturnValue(height);
    }
}
