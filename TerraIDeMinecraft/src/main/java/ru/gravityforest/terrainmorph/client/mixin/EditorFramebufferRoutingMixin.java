package ru.gravityforest.terrainmorph.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.gravityforest.terrainmorph.client.EditorWorldViewportTarget;

@Mixin(MinecraftClient.class)
public abstract class EditorFramebufferRoutingMixin {
    @Inject(method = "getFramebuffer", at = @At("HEAD"), cancellable = true)
    private void terraide$worldFramebuffer(CallbackInfoReturnable<Framebuffer> callback) {
        Framebuffer target = EditorWorldViewportTarget.currentWorldTarget();
        if (target != null) callback.setReturnValue(target);
    }
}
