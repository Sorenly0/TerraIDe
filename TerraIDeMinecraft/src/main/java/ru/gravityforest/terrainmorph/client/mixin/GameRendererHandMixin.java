package ru.gravityforest.terrainmorph.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen;


@Mixin(GameRenderer.class)
public abstract class GameRendererHandMixin {
    @Inject(method="renderHand",at=@At("HEAD"),cancellable=true)
    private void terraide$hideHand(CallbackInfo ci) {
        if(MinecraftClient.getInstance().currentScreen instanceof TerrainMorphScreen)ci.cancel();
    }
}
