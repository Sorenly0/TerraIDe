package ru.gravityforest.terrainmorph.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.DebugHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.gravityforest.terrainmorph.client.EditorViewport;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen;

@Mixin(DebugHud.class)
public abstract class EditorDebugHudMixin {
    private boolean terraide$debugInViewport;

    @Inject(method = "render", at = @At("HEAD"))
    private void terraide$beginDebug(DrawContext context, CallbackInfo ci) {
        terraide$debugInViewport = false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof TerrainMorphScreen)) return;
        int width = client.getWindow().getScaledWidth();
        int height = client.getWindow().getScaledHeight();
        if (width <= 0 || height <= 0) return;
        EditorViewport.Area area = EditorViewport.area(width, height);
        float scale = EditorViewport.debugScale(width, height);
        context.enableScissor(area.left(), area.top(), area.right(), area.bottom());
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(area.left() + 3, area.top() + 3);
        context.getMatrices().scale(scale, scale);
        terraide$debugInViewport = true;
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void terraide$endDebug(DrawContext context, CallbackInfo ci) {
        if (!terraide$debugInViewport) return;
        context.getMatrices().popMatrix();
        context.disableScissor();
        terraide$debugInViewport = false;
    }
}
