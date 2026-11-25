package ru.gravityforest.terrainmorph.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.debug.DebugHudLines;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.gravityforest.terrainmorph.client.EditorDebugResolution;
import ru.gravityforest.terrainmorph.client.EditorWorldViewportTarget;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen;

import java.util.ArrayList;
import java.util.Collection;

/** Modify vanilla system_specs F3 entry, without modifying GLFW window dimensions. */
@Mixin(targets = "net.minecraft.client.gui.hud.debug.SystemSpecsDebugHudEntry")
public abstract class EditorSystemSpecsDebugMixin {
    private static String terraide$replace(String original) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof TerrainMorphScreen)
                || !EditorWorldViewportTarget.isEnabled()) return original;
        return EditorDebugResolution.replaceDisplayResolution(original,
                EditorWorldViewportTarget.actualColorWidth(),
                EditorWorldViewportTarget.actualColorHeight());
    }

    // The system-specs entry may submit lines as a collection or individually.
    // Redirect only its DebugHudLines calls, preserving the rest of vanilla F3.
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/hud/debug/DebugHudLines;addLineToSection(Lnet/minecraft/util/Identifier;Ljava/lang/String;)V"), require = 0)
    private void terraide$sectionLine(DebugHudLines lines, Identifier section, String line) {
        lines.addLineToSection(section, terraide$replace(line));
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/hud/debug/DebugHudLines;addLinesToSection(Lnet/minecraft/util/Identifier;Ljava/util/Collection;)V"), require = 0)
    private void terraide$sectionLines(DebugHudLines lines, Identifier section, Collection<String> original) {
        ArrayList<String> result = new ArrayList<>(original.size());
        for (String line : original) result.add(terraide$replace(line));
        lines.addLinesToSection(section, result);
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/hud/debug/DebugHudLines;addLine(Ljava/lang/String;)V"), require = 0)
    private void terraide$line(DebugHudLines lines, String line) {
        lines.addLine(terraide$replace(line));
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/hud/debug/DebugHudLines;addPriorityLine(Ljava/lang/String;)V"), require = 0)
    private void terraide$priorityLine(DebugHudLines lines, String line) {
        lines.addPriorityLine(terraide$replace(line));
    }
}
