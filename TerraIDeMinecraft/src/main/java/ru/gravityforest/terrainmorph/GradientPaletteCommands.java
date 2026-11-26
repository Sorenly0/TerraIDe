package ru.gravityforest.terrainmorph;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import ru.gravityforest.terrainmorph.core.GradientBezier;
import ru.gravityforest.terrainmorph.core.GradientCategories;
import ru.gravityforest.terrainmorph.core.GradientPalette;
import ru.gravityforest.terrainmorph.core.GradientLimit;
import ru.gravityforest.terrainmorph.core.GradientWeights;

import static ru.gravityforest.terrainmorph.MaterialCandidateSelector.isUnsafe;
import static ru.gravityforest.terrainmorph.TerrainMorphMod.check;
import static ru.gravityforest.terrainmorph.TerrainMorphMod.settings;
import static ru.gravityforest.terrainmorph.TerrainMorphMod.error;
import static ru.gravityforest.terrainmorph.TerrainMorphMod.info;
import static ru.gravityforest.terrainmorph.TerrainMorphMod.resetGradientSession;

final class GradientPaletteCommands {
    private GradientPaletteCommands() { }
    static int gradientCategory(ServerCommandSource source, String value) {
        if (!check(source) || !GradientCategories.valid(value)) {
            error(source, "Недопустимая категория градиента");
            return 0;
        }
        TerrainBrushSettings settings = settings(source);
        if (!settings.gradientCategory.equals(value)) {
            settings.gradientCategory = value;
            
            resetGradientSession(source);
        }
        return 1;
    }

    private static List<String> gradientIds(TerrainBrushSettings settings) {
        List<String> ids = new ArrayList<>();
        for(Block stop:settings.gradientStops) ids.add(Registries.BLOCK.getId(stop).toString());
        return ids;
    }

    private static void normalizeGradientWeights(TerrainBrushSettings settings) {
        List<String> ids=gradientIds(settings);
        if(settings.gradientWeights.size()!=ids.size()) {
            settings.gradientWeights.clear();
            for(int i=0;i<ids.size();i++)settings.gradientWeights.add(1);
        }
        List<Integer> result=GradientWeights.normalize(ids,settings.gradientWeights);
        settings.gradientWeights.clear();settings.gradientWeights.addAll(result);
    }

    static int gradientWeights(ServerCommandSource source,String csv) {
        if(!check(source))return 0;
        TerrainBrushSettings s=settings(source);
        String[] parts=csv.split(",",-1);
        if(parts.length!=s.gradientStops.size()) {error(source,"Не совпадает количество весов и блоков");return 0;}
        List<Integer> weights=new ArrayList<>();
        try {
            for(String part:parts) {
                int value=Integer.parseInt(part.trim());
                if(value<0||value>100) {error(source,"Вес должен быть от 0 до 100");return 0;}
                weights.add(value);
            }
        } catch(NumberFormatException exception) {error(source,"Неверные проценты");return 0;}
        
        s.gradientWeights.clear();s.gradientWeights.addAll(GradientWeights.normalize(gradientIds(s),weights));
        resetGradientSession(source);
        return 1;
    }

    static int gradientSoftness(ServerCommandSource source, int value) {
        if (!check(source)) return 0;
        TerrainBrushSettings settings = settings(source);
        settings.gradientSoftness = Math.clamp(value, 0, 100);
        resetGradientSession(source);
        return 1;
    }

    static int gradientCurve(ServerCommandSource source, String value) {
        if (!check(source) || !GradientBezier.valid(value)) {
            error(source, "Неизвестный профиль кривой Безье");
            return 0;
        }
        TerrainBrushSettings settings = settings(source);
        if (!settings.gradientCurve.equals(value)) {
            settings.gradientCurve = value;
            resetGradientSession(source);
        }
        return 1;
    }

    static int gradientMode(ServerCommandSource source, String value) {
        if (!check(source) || (!value.equals("continue") && !value.equals("overwrite"))) return 0;
        settings(source).gradientContinue = value.equals("continue");
        
        
        return 1;
    }

    static boolean validGradientBlock(Block block, ServerWorld world) {
        BlockState state = block.getDefaultState();
        
        
        return !isUnsafe(block) && !state.hasBlockEntity()
                && state.getFluidState().isEmpty()
                && state.isFullCube(world, BlockPos.ORIGIN)
                && !block.asItem().getDefaultStack().isEmpty();
    }

    static int gradientLimit(ServerCommandSource source, int value) {
        if (!check(source)) return 0;
        if (!GradientLimit.valid(value)) {
            error(source, "Допустимые лимиты градиента: 24, 32, 48, 64, 96");
            return 0;
        }
        settings(source).gradientLimit = value;
        // Existing materials are not deleted when the cap is reduced.
        return 1;
    }

    static int gradientAdd(ServerCommandSource source, String name) {
        if (!check(source)) return 0;
        Identifier id = Identifier.tryParse(name);
        if (id == null || !Registries.BLOCK.containsId(id)) { error(source,"Неизвестный блок"); return 0; }
        Block block = Registries.BLOCK.get(id);
        if (!validGradientBlock(block, source.getWorld())) { error(source,"Нужен полноценный кубический блок"); return 0; }
        TerrainBrushSettings settings = settings(source);
        List<Block> result = GradientPalette.add(settings.gradientStops, block, settings.gradientLimit);
        if (settings.gradientStops.size() >= settings.gradientLimit && result.size() == settings.gradientStops.size()) {
            error(source,"Лимит градиента: " + settings.gradientLimit + ". Увеличь его в настройках TerraIDE → Палитра.");
            return 0;
        }
        if (result.size() == settings.gradientStops.size()) return 0;
        settings.gradientStops.clear(); settings.gradientStops.addAll(result);
        settings.gradientWeights.add(1);
        normalizeGradientWeights(settings);
        List<Integer> balanced=GradientWeights.set(gradientIds(settings),settings.gradientWeights,
                settings.gradientStops.size()-1,Math.max(1,100/settings.gradientStops.size()));
        settings.gradientWeights.clear();settings.gradientWeights.addAll(balanced);
        resetGradientSession(source);
        return 1;
    }

    static int gradientRemove(ServerCommandSource source, int index) {
        if (!check(source)) return 0;
        List<Block> palette = settings(source).gradientStops;
        if (index >= palette.size()) return 0;
        palette.remove(index);
        settings(source).gradientWeights.remove(index);
        normalizeGradientWeights(settings(source));
        resetGradientSession(source);
        return 1;
    }

    static int gradientMove(ServerCommandSource source, int from, int to) {
        if (!check(source)) return 0;
        List<Block> palette = settings(source).gradientStops;
        if (from >= palette.size() || to >= palette.size()) return 0;
        List<Block> moved = GradientPalette.move(palette, from, to);
        List<Integer> movedWeights=GradientPalette.move(settings(source).gradientWeights,from,to);
        palette.clear(); palette.addAll(moved);
        settings(source).gradientWeights.clear();settings(source).gradientWeights.addAll(movedWeights);
        resetGradientSession(source);
        return 1;
    }

    static int gradientNew(ServerCommandSource source) {
        if (!check(source)) return 0;
        resetGradientSession(source);
        info(source,"§aНовая область градиента. Палитра сохранена.");
        return 1;
    }

    static int gradientClear(ServerCommandSource source) {
        if (!check(source)) return 0;
        settings(source).gradientStops.clear();
        settings(source).gradientWeights.clear();
        resetGradientSession(source);
        return 1;
    }
}
