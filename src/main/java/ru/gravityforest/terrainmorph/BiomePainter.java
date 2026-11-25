package ru.gravityforest.terrainmorph;

import java.util.List;
import com.mojang.datafixers.util.Either;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.command.FillBiomeCommand;
import net.minecraft.util.Identifier;
import net.minecraft.world.biome.Biome;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import ru.gravityforest.terrainmorph.core.BiomeBrushArea;


final class BiomePainter {
    private BiomePainter() { }
    record Result(int changed, String message) { }

    static Result paint(ServerCommandSource source, TerrainBrushSettings settings,
                        int x, int y, int z, String face, String id) {
        Identifier biomeId = Identifier.tryParse(id);
        if (biomeId == null)
            return new Result(0, "Не применено: неправильный идентификатор биома: " + id);
        ServerWorld world = source.getWorld();
        if (y < world.getBottomY() || y > world.getTopYInclusive())
            return new Result(0, "Не применено: высота за пределами мира.");
        int bottom=world.getBottomY(), top=world.getTopYInclusive();
        if (settings.heightMaskEnabled) {
            // Biomes are stored in 4x4x4 cells. Include only entire cells
            // inside the selected inclusive Y interval.
            bottom=Math.max(bottom, Math.floorDiv(settings.natureMinY+3,4)*4);
            top=Math.min(top, Math.floorDiv(settings.natureMaxY-3,4)*4+3);
            if(bottom>top)return new Result(0,"Высотная маска не содержит целой секции биома 4×4×4.");
        }
        List<BiomeBrushArea.Span> spans;
        try {
            spans = BiomeBrushArea.spans(x, y, z, face, settings.brushShape,
                    settings.radius, settings.brushHeight, Math.max(4, settings.depth),
                    bottom, top);
        } catch (IllegalArgumentException ex) {
            return new Result(0, "Не применено: неправильная форма кисти.");
        }
        if (spans.isEmpty() || spans.size() > 256)
            return new Result(0, "Не применено: область пуста или слишком сложная.");
        int potential = 0;
        for (BiomeBrushArea.Span span : spans) {
            for (int cx = span.minX() >> 4; cx <= span.maxX() >> 4; cx++)
                for (int cz = span.minZ() >> 4; cz <= span.maxZ() >> 4; cz++)
                    if (!world.isChunkLoaded(cx, cz))
                        return new Result(0, "Не применено: часть области находится в незагруженных чанках.");
            potential += span.cells();
        }
        RegistryKey<Biome> key = RegistryKey.of(RegistryKeys.BIOME, biomeId);
        java.util.Optional<RegistryEntry.Reference<Biome>> entry = world.getRegistryManager()
                .getOrThrow(RegistryKeys.BIOME).getOptional(key);
        if (entry.isEmpty())
            return new Result(0, "Не применено: биом не найден в реестре мира: " + id);
        String original = biomeAt(world, x, y, z);
        int different = countDifferent(world, spans, id);
        if (different == 0)
            return new Result(0, "Без изменений: " + id + " уже установлен в выбранной области (" + potential + " ячеек).");
        String failure = null;
        for (BiomeBrushArea.Span span : spans) {
            Either<Integer, CommandSyntaxException> outcome = FillBiomeCommand.fillBiome(
                    world, new BlockPos(span.minX(), span.minY(), span.minZ()),
                    new BlockPos(span.maxX(), span.maxY(), span.maxZ()), entry.get());
            if (outcome.right().isPresent()) {
                failure = outcome.right().get().getRawMessage().getString();
                break;
            }
        }
        int actual = Math.max(0, different - countDifferent(world, spans, id));
        if (failure != null)
            return new Result(actual, "Биом изменён частично: " + actual + " ячеек. Ошибка: " + failure);
        if (actual == 0)
            return new Result(0, "Не изменено: сервер не подтвердил изменение биомов.");
        return new Result(actual, "Изменено " + actual + " биомных ячеек: " + original + " → " + id
                + ". Форма: " + settings.brushShape + ", радиус: " + settings.radius
                + ". Проверка: F3 → Biome. Ctrl+Z не отменяет биомы.");
    }

    private static int countDifferent(ServerWorld world, List<BiomeBrushArea.Span> spans, String id) {
        int count = 0;
        for (BiomeBrushArea.Span span : spans)
            for (int cx = span.minX(); cx <= span.maxX(); cx += 4)
                if (!id.equals(biomeAt(world, cx, span.minY(), span.minZ()))) count++;
        return count;
    }

    private static String biomeAt(ServerWorld world,int x,int y,int z) {
        return world.getBiome(new BlockPos(x,y,z)).getKey()
                .map(key->key.getValue().toString()).orElse("неизвестно");
    }
}
