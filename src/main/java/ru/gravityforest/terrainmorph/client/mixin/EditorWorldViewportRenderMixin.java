package ru.gravityforest.terrainmorph.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.gravityforest.terrainmorph.client.EditorWorldViewportTarget;
import ru.gravityforest.terrainmorph.client.EditorRenderMetrics;

@Mixin(GameRenderer.class)
public abstract class EditorWorldViewportRenderMixin {
    @Inject(method = "renderWorld", at = @At("HEAD"))
    private void terraide$beforeWorld(RenderTickCounter counter, CallbackInfo callback) {
        EditorRenderMetrics.beginWorld();
        EditorWorldViewportTarget.begin(MinecraftClient.getInstance());
    }

    @Inject(method = "renderWorld", at = @At("RETURN"))
    private void terraide$afterWorld(RenderTickCounter counter, CallbackInfo callback) {
        EditorWorldViewportTarget.finish();
        EditorRenderMetrics.endWorld();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void terraide$ensureViewportEnded(RenderTickCounter counter, boolean tick, CallbackInfo callback) {
        EditorWorldViewportTarget.finish();
    }
}
