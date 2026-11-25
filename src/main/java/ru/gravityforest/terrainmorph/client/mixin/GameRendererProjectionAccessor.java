package ru.gravityforest.terrainmorph.client.mixin;

import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;


@Mixin(GameRenderer.class)
public interface GameRendererProjectionAccessor {
    @Invoker("getProjectionMatrix")
    Matrix4f terrainmorph$getProjectionMatrix(float tickDelta);
}
