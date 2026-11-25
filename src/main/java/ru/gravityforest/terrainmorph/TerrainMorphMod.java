package ru.gravityforest.terrainmorph;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.FallingBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.NeighborUpdatePolicy;
import ru.gravityforest.terrainmorph.core.LocalSmoothingPalette;
import ru.gravityforest.terrainmorph.core.ColorMatchMemo;
import ru.gravityforest.terrainmorph.core.BrushPlane;
import ru.gravityforest.terrainmorph.core.BrushFootprint;
import ru.gravityforest.terrainmorph.core.BrushVolume;
import ru.gravityforest.terrainmorph.core.BrushLayerStencil;
import ru.gravityforest.terrainmorph.core.PaintJobProgress;
import ru.gravityforest.terrainmorph.core.PendingPaintStroke;
import ru.gravityforest.terrainmorph.core.BrushStrokePath;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.MaterialFamily;
import ru.gravityforest.terrainmorph.core.TerrainSamplingGroups;
import ru.gravityforest.terrainmorph.core.TerrainTransitionPolicy;
import ru.gravityforest.terrainmorph.core.BiomeBrushArea;
import ru.gravityforest.terrainmorph.core.TonalSteps;
import ru.gravityforest.terrainmorph.core.TonalNeighborhood;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.Stroke;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.GradientSession;
import ru.gravityforest.terrainmorph.TerrainEditingSessions.GradientCell;
import ru.gravityforest.terrainmorph.core.GradientField;
import ru.gravityforest.terrainmorph.core.GradientStrokeProgress;
import ru.gravityforest.terrainmorph.core.GradientDither;
import ru.gravityforest.terrainmorph.core.GradientBezier;
import ru.gravityforest.terrainmorph.core.GradientPalette;
import ru.gravityforest.terrainmorph.core.GradientWeights;
import ru.gravityforest.terrainmorph.core.GradientCategories;
import ru.gravityforest.terrainmorph.core.PaintMask;
import ru.gravityforest.terrainmorph.core.MaskRules;
import ru.gravityforest.terrainmorph.core.MaskBlockCategories;
import ru.gravityforest.terrainmorph.core.BlendScatter;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.NaturePlacementRules;
import ru.gravityforest.terrainmorph.core.NatureEnvironment;
import ru.gravityforest.terrainmorph.core.TerrainFeatureMap;
import ru.gravityforest.terrainmorph.core.GeologyProfile;
import net.minecraft.particle.ParticleTypes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.Iterator;
import java.util.Collections;
import ru.gravityforest.terrainmorph.core.SectionVoxelVisitSet;

import net.minecraft.registry.tag.FluidTags;

import static ru.gravityforest.terrainmorph.FallingBlockSupport.*;
import static ru.gravityforest.terrainmorph.WorldEditWriter.*;
import static ru.gravityforest.terrainmorph.SnapshotBrushEngine.applySnapshot;
import static ru.gravityforest.terrainmorph.MaterialCandidateSelector.*;
import static ru.gravityforest.terrainmorph.SurfaceSampler.*;
import static ru.gravityforest.terrainmorph.GradientPaletteCommands.validGradientBlock;
import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;


public final class TerrainMorphMod implements ModInitializer {
    static final int MAX_RADIUS = 16;
    static final int MAX_REACH = 768;
    private static final int MAX_INTERPOLATED_STAMPS = 24;
    private static final int MAX_INTERPOLATED_VOLUME_STAMPS = 3;
    static void resetGradientSession(ServerCommandSource source) {
        TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
    }
    private static final ColorCatalog CATALOG = new ColorCatalog();
    private static boolean catalogReady;
    private static final Map<UUID, Long> BIOME_FEEDBACK_TIMES = new HashMap<>();
    private static final PaintScheduler PAINT_SCHEDULER = new PaintScheduler(CATALOG);
    private static final HistoryCommandController HISTORY_COMMANDS=new HistoryCommandController(PAINT_SCHEDULER::editorBusy);
    static boolean historyPending(UUID id){return HISTORY_COMMANDS.pending(id);}

    static Map<String,MaterialCandidate> materialLookup(List<MaterialCandidate> candidates) {
        Map<String,MaterialCandidate> result=new HashMap<>(Math.max(16,candidates.size()*2));
        for(MaterialCandidate candidate:candidates)result.put(candidate.id(),candidate);
        return result;
    }

    static int paintProfile(ServerCommandSource source) { return PAINT_SCHEDULER.paintProfile(source); }
    static long remainingTickNanos(long now) { return PAINT_SCHEDULER.remainingTickNanos(now); }
    private static boolean editorBusy(UUID id) { return PAINT_SCHEDULER.editorBusy(id)||historyPending(id); }

    @Override
    public void onInitialize() {
        PaintChunkWindow.initialize();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            PAINT_SCHEDULER.close();
            TerrainEditHistory.closeAll();
            HISTORY_COMMANDS.clear();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                dispatcher.register(TerrainCommandTree.commands()));
        
        PayloadTypeRegistry.playC2S().register(EditorCameraPayload.ID, EditorCameraPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(EditorCameraPayload.ID,
                (payload, context) -> EditorCameraSessions.accept(context.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(EditorCameraSessions::serverTick);
        ServerTickEvents.START_SERVER_TICK.register(server -> PAINT_SCHEDULER.startTick());
        ServerTickEvents.END_SERVER_TICK.register(PAINT_SCHEDULER::tickPaintJobs);
        ServerTickEvents.END_SERVER_TICK.register(TerrainEditHistory::serverTick);
        ServerTickEvents.END_SERVER_TICK.register(HISTORY_COMMANDS::tick);
        PayloadTypeRegistry.playS2C().register(HistoryStatusPayload.ID,HistoryStatusPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PaintStrokePayload.ID,PaintStrokePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PaintProgressPayload.ID,PaintProgressPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PaintStrokePayload.ID,
                (payload,context)->context.server().execute(()->PAINT_SCHEDULER.receivePaintChunk(context.server(),context.player(),payload)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            EditorCameraSessions.onDisconnect(handler.getPlayer());
            UUID id=handler.getPlayer().getUuid();
            HISTORY_COMMANDS.disconnect(id);
            TerrainEditHistory.clearPlayer(id);
            TerrainEditingSessions.clearPlayer(id);
            BIOME_FEEDBACK_TIMES.remove(id);
            PAINT_SCHEDULER.disconnect(id);
        });
    }





    static int setFallingFoundation(ServerCommandSource source,String mode) {
        if(!check(source) || !(mode.equals("on")||mode.equals("off")))return 0;
        TerrainBrushSettings s=settings(source);
        if(mode.equals("on"))s.foundationTools.add(s.studioTool);
        else s.foundationTools.remove(s.studioTool);
        return 1;
    }

    static int selectPaintBlock(ServerCommandSource source,String id) {
        if(!check(source))return 0;
        Identifier key=Identifier.tryParse(id);
        if(key==null || !Registries.BLOCK.containsId(key))return 0;
        Block block=Registries.BLOCK.get(key);
        BlockState state=block.getDefaultState();
        if(block==Blocks.AIR || block==Blocks.BEDROCK || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || block.asItem().getDefaultStack().isEmpty()
                || !ru.gravityforest.terrainmorph.core.SurfaceSamplePolicy.brushSurface(
                        state.isFullCube(source.getWorld(),BlockPos.ORIGIN),state.isIn(BlockTags.LEAVES)))return 0;
        settings(source).paintBlock=block;
        return 1;
    }
    static int studio(ServerCommandSource source, String field, String value) {
        if (!check(source)) return 0;
        TerrainBrushSettings s = settings(source);
        switch (field) {
            case "tool" -> {
                if (!List.of("none", "harmony", "gradient", "gradient_brush", "single_brush", "temperature", "tone", "material_median", "tonal_dark", "tonal_light", "tonal_median", "tonal_erode", "tonal_dilate", "tonal_open", "tonal_close", "saturation", "sat_more", "sat_less", "rgb_median", "rgb_mean", "rgb_gaussian", "rgb_contrast", "rgb_brighten", "rgb_darken", "blend_scatter",
                        "nature_cliff", "nature_forest", "nature_moss", "nature_shore", "nature_talus",
                        "nature_strata", "nature_transition", "nature_weather", "nature_grass").contains(value)) return 0;
                s.studioTool = value;
                
            }
            case "harmony" -> {
                if (!List.of("analog", "complement", "triad", "split_complement", "tetrad", "monochrome").contains(value)) return 0;
                s.harmony = value;
            }
            case "temperature" -> {
                if (!List.of("warm", "cool").contains(value)) return 0;
                s.temperature = value;
            }
            case "saturationMode" -> {
                if (!List.of("more", "less").contains(value)) return 0;
                s.saturationMode=value;
            }
            case "temperatureLight" -> {
                if (!List.of("keep", "free").contains(value)) return 0;
                s.temperatureKeepLight=value.equals("keep");
            }
            case "kernelShape" -> {
                if (!List.of("circle", "square").contains(value)) return 0;
                s.squareKernel=value.equals("square");
            }
            case "family" -> {
                if (!value.equals("on") && !value.equals("off")) return 0;
                s.paintMask = value.equals("on") ? PaintMask.SAME : PaintMask.ALL;
            }
            default -> { return 0; }
        }
        
        return 1;
    }


    static int paintMask(ServerCommandSource source, String value) {
        if (!check(source) || !PaintMask.valid(value)) {
            error(source, "Неизвестная маска: " + value);
            return 0;
        }
        TerrainBrushSettings s = settings(source);
        if (!s.paintMask.equals(value)) {
            s.paintMask = value;
            s.sourceMask = PaintMask.SAME.equals(value) ? PaintMask.ALL : value;
            s.targetMask = value;
            TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
        }
        return 1;
    }

    static int setSeparateMask(ServerCommandSource source,boolean sourceMask,String value) {
        if(!check(source)||!PaintMask.valid(value))return 0;
        TerrainBrushSettings settings=settings(source);
        if(sourceMask)settings.sourceMask=value;
        else settings.targetMask=value;
        TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
        return 1;
    }

    
    static int maskGroup(ServerCommandSource source,boolean sourceSide,boolean add,String category) {
        if(!check(source) || !MaskBlockCategories.valid(category) || category.equals("all"))return 0;
        TerrainBrushSettings settings=settings(source);
        Set<String> selected=sourceSide?settings.sourceBlocks:settings.targetBlocks;
        ServerWorld world=source.getWorld();
        List<String> ids=new ArrayList<>();
        for(Block block:Registries.BLOCK) {
            Identifier key=Registries.BLOCK.getId(block);
            String name=key.getPath();
            if(!key.getNamespace().equals("minecraft") || !MaskBlockCategories.matches(category,key.toString())
                    || name.contains("glazed_terracotta") || name.contains("command_block")
                    || name.contains("spawner") || name.contains("structure") || name.contains("portal")
                    || block==Blocks.BEDROCK || block==Blocks.BARRIER || block.getDefaultState().hasBlockEntity()
                    || !block.getDefaultState().getFluidState().isEmpty()
                    || !ru.gravityforest.terrainmorph.core.SurfaceSamplePolicy.brushSurface(
                        block.getDefaultState().isFullCube(world,BlockPos.ORIGIN),
                        block.getDefaultState().isIn(BlockTags.LEAVES))
                    || block.asItem().getDefaultStack().isEmpty())continue;
            ids.add(key.toString());
        }
        ids.sort(String::compareTo);
        int count=0;
        for(String id:ids) {
            if(add) {
                if(!selected.contains(id) && selected.size()<128){selected.add(id);count++;}
            } else if(selected.remove(id))count++;
        }
        if(add) {
            if(sourceSide)settings.sourceMask=PaintMask.CUSTOM;
            else settings.targetMask=PaintMask.CUSTOM;
        }
        TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
        return count;
    }

    static int sourceBlock(ServerCommandSource source, String operation, String id) {
        if (!check(source)) return 0;
        return maskBlock(source,true,operation,id);
    }
    static int maskBlock(ServerCommandSource source, boolean sourceSide, String operation, String id) {
        if (!check(source)) return 0;
        TerrainBrushSettings settings = settings(source);
        Set<String> blocks = sourceSide ? settings.sourceBlocks : settings.targetBlocks;
        if (operation.equals("clear")) {
            blocks.clear();
        } else {
            Identifier parsed = Identifier.tryParse(id);
            if (parsed == null || !"minecraft".equals(parsed.getNamespace())
                    || !Registries.BLOCK.containsId(parsed)) return 0;
            String blockId = parsed.toString();
            if (operation.equals("add")) {
                if (blocks.size() >= 128 && !blocks.contains(blockId)) return 0;
                blocks.add(blockId);
            } else if (operation.equals("remove")) blocks.remove(blockId);
            else return 0;
        }
        TerrainEditingSessions.clearGradient(source.getPlayer().getUuid());
        return 1;
    }
    private static boolean sourceAllowed(TerrainBrushSettings s, String blockId) {
        return ru.gravityforest.terrainmorph.core.SourceBlockMask.allows(
                s.sourceMask, s.sourceBlocks, blockId);
    }


















    static int inspect3d(ServerCommandSource source, String action, BlockPos anchor, String faceName) {
        if (!check(source) || !ensureCatalog(source)) return 0;
        Direction face;
        try { face = Direction.valueOf(faceName.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { error(source, "Неверная грань"); return 0; }
        ServerWorld world = source.getWorld();
        if (source.getPlayer().squaredDistanceTo(anchor.getX()+.5, anchor.getY()+.5, anchor.getZ()+.5) > (double) settings(source).reach * settings(source).reach
                || !world.isChunkLoaded(anchor.getX() >> 4, anchor.getZ() >> 4)) return 0;
        TerrainBrushSettings s = settings(source);
        BlockState clicked = world.getBlockState(anchor);
        if (clicked.isAir()) { error(source, "Сначала наведи прицел на блок"); return 0; }
        int sampled = CATALOG.color(clicked.getBlock());
        if (action.equals("sample")) {
            s.anchor = sampled;
            info(source, "§aПипетка: §f" + Registries.BLOCK.getId(clicked.getBlock()) + "  "
                    + ColorScience.hex(sampled) + "  L=" + String.format(Locale.ROOT, "%.2f", ColorScience.toLab(sampled).l()));
            return 1;
        }
        if (!editable(world, anchor, clicked, s)) { error(source, "Блок защищён настройкой 'Исходные'"); return 0; }
        TerrainSnapshot snap = capturePlane(CATALOG,world, anchor, face, Math.max(s.radius,s.brushHeight) + 2*s.kernel + 1, s);
        if (action.equals("analyze")) {
            Map<Block,Integer> counts = new HashMap<>();
            int valid = 0;
            for (int row=0; row<snap.grid().height(); row++) for (int col=0; col<snap.grid().width(); col++) {
                if (!insideBrush(s,col - snap.center(), row - snap.center())) continue;
                BlockState state = snap.states()[row][col];
                if (state == null) continue;
                counts.merge(state.getBlock(), 1, Integer::sum); valid++;
            }
            info(source, "§aАнализ поверхности: §f" + valid + " блоков, " + counts.size() + " материалов");
            counts.entrySet().stream().sorted((a,b)->Integer.compare(b.getValue(),a.getValue()))
                    .limit(5).forEach(e -> info(source, "§7" + Registries.BLOCK.getId(e.getKey())
                            + "  " + e.getValue() + " шт.  " + ColorScience.hex(CATALOG.color(e.getKey()))));
            return valid;
        }
        List<MaterialCandidate> available = candidates(CATALOG,world, s);
        if (available.isEmpty() && !s.studioTool.equals("gradient_brush") && !s.studioTool.equals("single_brush")) { error(source, "Палитра пуста"); return 0; }
        Map<BlockPos,BlockState> proposed = new LinkedHashMap<>();
        int predicted = applySnapshot(world, snap, s, available, true, null, proposed);
        info(source, "§eПредпросмотр: §f" + predicted + " предполагаемых замен; мир не изменён");
        if (predicted == 0) info(source, "§7Если ожидаешь замены: проверь семейство, исходный блок и выходную палитру (safe/natural/custom). У некоторых ванильных блоков нет цветовых аналогов.");
        Map<Block,Integer> afterCounts = new HashMap<>();
        for (BlockState state : proposed.values()) afterCounts.merge(state.getBlock(), 1, Integer::sum);
        afterCounts.entrySet().stream().sorted((a,b)->Integer.compare(b.getValue(), a.getValue()))
                .limit(4).forEach(e -> info(source, "§7→ " + Registries.BLOCK.getId(e.getKey())
                        + "  " + e.getValue() + " блоков"));
        int count = 0;
        for (BlockPos p : proposed.keySet()) {
            if (count++ >= 100) break;
            world.spawnParticles(source.getPlayer(), ParticleTypes.END_ROD, true, true,
                    p.getX()+.5 + face.getOffsetX()*.56, p.getY()+.5+face.getOffsetY()*.56,
                    p.getZ()+.5+face.getOffsetZ()*.56, 1, 0, 0, 0, 0);
        }
        return predicted;
    }

    static int setBrushShape(ServerCommandSource source, String shape) {
        if (!check(source)) return 0;
        if (!BrushFootprint.valid(shape)) {
            error(source,"Форма: circle, oval, square, rectangle, diamond");
            return 0;
        }
        settings(source).brushShape=shape;
        return 1;
    }

    static boolean insideBrush(TerrainBrushSettings s,int u,int v) {
        return BrushFootprint.contains(s.brushShape,u,v,s.radius,s.brushHeight);
    }

    static TerrainBrushSettings settings(ServerCommandSource source) {
        return TerrainEditingSessions.settings(source.getPlayer().getUuid());
    }

    static boolean check(ServerCommandSource source) {
        if (source.getPlayer() == null) { error(source, "Команды доступны только игроку."); return false; }
        return true;
    }

    static boolean ensureCatalog(ServerCommandSource source) {
        if (!catalogReady) {
            try { CATALOG.reload(source.getWorld()); catalogReady = true; }
            catch (IOException e) { error(source, "Ошибка индекса цветов: " + e.getMessage()); return false; }
        }
        return true;
    }

    static int help(ServerCommandSource source) {
        info(source, "§aTerraIDE 0.7.77§f: G — редактор; ЛКМ — камера, ПКМ — кисть, WASD — движение.");
        info(source, "§7/terrainfx operation median | erode | dilate | open | close | mean | gaussian | brighten | darken | contrast | saturate | desaturate");
        info(source, "§7/terrainfx radius 6; /terrainfx reach 128; /terrainfx kernel 1; /terrainfx strength 100");
        info(source, "§7/terrainfx palette mode safe|natural|all|custom; /terrainfx palette add minecraft:tuff");
        info(source, "§7/terrainfx studio saturation|tonal_dark|tonal_light|harmony|temperature|gradient");
        info(source, "§7/terrainfx harmony analog|complement|triad|split_complement|tetrad|monochrome; /terrainfx family on");
        info(source, "§7/terrainfx saturation-mode more|less; /terrainfx saturation-steps 1..4");
        info(source, "§7/terrainfx source-mask custom; /terrainfx source-block clear|add|remove minecraft:stone");
        info(source, "§7/terrainfx temperature-light keep|free; /terrainfx kernel-shape circle|square");
        info(source, "§7/terrainfx sample3d, analyze3d, preview3d x y z face; /terrainfx undo; /terrainfx redo; /terrainfx history");
        return 1;
    }

    static int status(ServerCommandSource source) {
        if (!check(source) || !ensureCatalog(source)) return 0;
        TerrainBrushSettings s = settings(source);
        info(source, "§aФильтр: §f" + s.operation.name().toLowerCase(Locale.ROOT)
                + " | соседние блоки=" + (s.affectOtherBlocks ? "обновлять" : "сохранять")
                + " | запись в чанк=" + (s.fastChunkWrites && !s.affectOtherBlocks
                        ? "экспериментальная" : s.fastChunkWrites ? "ожидает отключения обновлений" : "обычная")
                + " | кисть=" + s.radius + " | ядро=" + s.kernel
                + " | дальность=" + s.reach + " | сила=" + s.strength + "% | склон=" + s.maxSlope);
        info(source, "§fИсточник=" + s.source + " | выходная палитра=" + s.mode + " | custom=" + s.custom.size()
                + " | цветов в каталоге=" + CATALOG.entries().size());
        info(source, "§fСтудия=" + s.studioTool + " | гармония=" + s.harmony + " | температура=" + s.temperature
                + " | источник=" + s.sourceMask + " (" + s.sourceBlocks.size() + " бл.) | замена=" + s.targetMask + " | пипетка=" + (s.anchor<0 ? "авто" : ColorScience.hex(s.anchor)));
        return 1;
    }

    static int configure(ServerCommandSource source, String field, int value) {
        if (!check(source)) return 0;
        TerrainBrushSettings s = settings(source);
        switch (field) {
            case "radius" -> s.radius = value;
            case "brushHeight" -> s.brushHeight = value;
            case "reach" -> s.reach = value;
            case "heightMask" -> s.heightMaskEnabled = value == 1;
            case "internalInfluence" -> s.internalBlocksInfluence = value == 1;
            case "affectOtherBlocks" -> s.affectOtherBlocks = value == 1;
            case "fastChunkWrites" -> s.fastChunkWrites = value == 1;
            case "kernel" -> s.kernel = value;
            case "strength" -> s.strength = value;
            case "slope" -> s.maxSlope = value;
            case "depth" -> s.depth = 1;
            case "saturationSteps" -> s.saturationSteps = Math.clamp(value,1,4);
            default -> { return 0; }
        }
        
        return 1;
    }

    static int configureNatureEnvironment(ServerCommandSource source, String mode) {
        if (!check(source)) return 0;
        if (!NatureEnvironment.valid(mode)) {
            error(source, "Неизвестная среда. Доступны: " + String.join(", ", NatureEnvironment.MODES));
            return 0;
        }
        settings(source).natureEnvironment = mode;
        return 1;
    }

    static int configureNatureGrass(ServerCommandSource source,String mode) {
        if(!check(source) || !(mode.equals("natural") || mode.equals("mostly")))return 0;
        settings(source).natureGrassMode=mode;
        return 1;
    }

    static int configureNatureGeology(ServerCommandSource source, String mode) {
        if (!check(source))return 0;
        if(!GeologyProfile.validMode(mode)) {
            error(source,"Неизвестная геология: "+String.join(", ",GeologyProfile.MODES));
            return 0;
        }
        settings(source).natureGeology=mode;
        return 1;
    }

    static int configureNature(ServerCommandSource source, String field, int value) {
        if (!check(source)) return 0;
        TerrainBrushSettings settings = settings(source);
        switch (field) {
            case "angle" -> settings.natureCliffAngle = Math.clamp(value, 0, 90);
            case "moisture" -> settings.natureMoisture = Math.clamp(value, 0, 100);
            case "patch" -> settings.naturePatchSize = Math.clamp(value, 3, 32);
            case "detail" -> settings.natureDetail = Math.clamp(value, 0, 100);
            case "minY" -> settings.natureMinY = Math.min(value, settings.natureMaxY);
            case "maxY" -> settings.natureMaxY = Math.max(value, settings.natureMinY);
            case "seed" -> settings.natureSeed = Math.clamp(value, 0, 9999);
            case "feather" -> settings.natureFeather = Math.clamp(value, 0, 30);
            case "strata" -> settings.natureStrataThickness = Math.clamp(value, 2, 24);
            case "tilt" -> settings.natureStrataTilt = Math.clamp(value, -8, 8);
            default -> { return 0; }
        }
        return 1;
    }

    static int operation(ServerCommandSource source, String name) {
        if (!check(source)) return 0;
        try {
            settings(source).operation = RgbFilter.Operation.parse(name);
            settings(source).studioTool = "none";
            info(source, "§aОперация: §f" + name + "§7. Изменений мира нет.");
            return 1;
        } catch (IllegalArgumentException ignored) {
            error(source, "Неизвестная операция. Список: /terrainfx help"); return 0;
        }
    }

    static int source(ServerCommandSource source, String mode) {
        if (!check(source)) return 0;
        if (!mode.equals("terrain") && !mode.equals("all")) { error(source, "terrain или all"); return 0; }
        settings(source).source = mode;
        info(source, "§aРедактируемые исходные блоки: " + mode + "§7. all может затронуть постройки!");
        return 1;
    }

    static int paletteMode(ServerCommandSource source, String mode) {
        if (!check(source)) return 0;
        if (!List.of("safe", "natural", "all", "custom").contains(mode)) {
            error(source, "safe, natural, all или custom"); return 0;
        }
        settings(source).mode = mode;
        info(source, "§aРежим выходной палитры: " + mode + "§7 (мир пока не изменён)");
        return 1;
    }

    static int paletteAdd(ServerCommandSource source, String idText) {
        if (!check(source)) return 0;
        Identifier id = Identifier.tryParse(idText);
        if (id == null || !Registries.BLOCK.containsId(id)) { error(source, "Нет такого блока: " + idText); return 0; }
        Block block = Registries.BLOCK.get(id);
        if (isUnsafe(block)) { error(source, "Нельзя добавлять воздух, технические или блоки с данными."); return 0; }
        TerrainBrushSettings s = settings(source);
        s.custom.add(block);
        s.mode = "custom";
        info(source, "§aДобавлен " + id + " в пользовательскую палитру. Теперь блоков: " + s.custom.size());
        return 1;
    }

    static int paletteRemove(ServerCommandSource source, String idText) {
        if (!check(source)) return 0;
        Identifier id = Identifier.tryParse(idText);
        if (id == null || !Registries.BLOCK.containsId(id)) { error(source, "Неизвестный блок: " + idText); return 0; }
        boolean removed = settings(source).custom.remove(Registries.BLOCK.get(id));
        info(source, removed ? "§aУдалён: " + idText : "§eЭтого блока нет в пользовательской палитре: " + idText);
        return removed ? 1 : 0;
    }

    static int paletteClear(ServerCommandSource source) {
        if (!check(source)) return 0;
        settings(source).custom.clear();
        info(source, "§aПользовательская палитра очищена. Режим не изменился.");
        return 1;
    }

    static int export(ServerCommandSource source) {
        if (!check(source) || !ensureCatalog(source)) return 0;
        try {
            int count = CATALOG.export();
            info(source, "§aЭкспортировано " + count + " блоков: config/terrainmorph/global_palette_export.csv");
            info(source, "§7Цвета основаны на map-color блоков. Для точного цвета текстур есть внешний экстрактор.");
            return count;
        } catch (IOException ex) { error(source, "Не удалось сохранить CSV: " + ex.getMessage()); return 0; }
    }

    static int reload(ServerCommandSource source) {
        if (!check(source)) return 0;
        try {
            int count = CATALOG.reload(source.getWorld());
            catalogReady = true;
            info(source, "§aПалитра RGB загружена: " + count + " блоков. Переопределения: config/terrainmorph/palette_overrides.csv");
            return count;
        } catch (IOException ex) { error(source, "Ошибка: " + ex.getMessage()); return 0; }
    }










    static int begin(ServerCommandSource source) {
        if (!check(source)) return 0;
        ServerPlayerEntity player = source.getPlayer();
        if(editorBusy(player.getUuid()))return 0;
        TerrainEditingSessions.startStroke(player.getUuid(), new Stroke(source.getWorld().getRegistryKey(), settings(source).affectOtherBlocks));
        if (settings(source).studioTool.equals("gradient_brush") && !settings(source).gradientContinue)
            TerrainEditingSessions.clearGradient(player.getUuid());
        return 1;
    }

    static int end(ServerCommandSource source) {
        if (!check(source)) return 0;
        if(editorBusy(source.getPlayer().getUuid()))return 0;
        Stroke stroke = TerrainEditingSessions.finishStroke(source.getPlayer().getUuid());
        return completeStroke(source,stroke);
    }

    private static int completeStroke(ServerCommandSource source,Stroke stroke) {
        return completeStroke(source,stroke,settings(source).studioTool);
    }
    static int completeStroke(ServerCommandSource source,Stroke stroke,String toolName) {
        if (stroke == null) return 0;
        // History and its displayed count must represent real, distinct net
        // changes, not the preview volume or positions restored to their start state.
        int effective = TerrainEditHistory.commit(source.getPlayer().getUuid(), stroke.worldKey,
                stroke.changes.snapshotNetChanges(), stroke.affectOtherBlocks);
        if (effective > 0) {
            info(source, "§8[TerraIDE:"+toolName+"] §aКисть: изменено " + effective + " блоков; /terrainfx undo"
                    + (stroke.capped ? " §e(достигнут лимит 1 000 000)" : "")
                    + (effective >= 100_000 ? " §6(крупное действие: отмена выполняется по тикам)" : ""));
        }
        return effective;
    }

    static int stamp(ServerCommandSource source, int x, int z, boolean preview) {
        if (!check(source) || editorBusy(source.getPlayer().getUuid())
                || !ensureCatalog(source)) return 0;
        ServerPlayerEntity player = source.getPlayer();
        double dx = player.getX() - x, dz = player.getZ() - z;
        TerrainBrushSettings s = settings(source);
        if (dx * dx + dz * dz > (double) s.reach * s.reach) {
            error(source, "Слишком далеко: максимальная дальность " + s.reach + " блоков."); return 0;
        }
        List<MaterialCandidate> available = candidates(CATALOG,source.getWorld(), s);
        if (available.isEmpty() && !s.studioTool.equals("gradient_brush") && !s.studioTool.equals("single_brush")) { error(source, "Выходная палитра пуста. /terrainfx palette mode natural"); return 0; }
        Stroke stroke = TerrainEditingSessions.currentStroke(player.getUuid());
        if (!preview && stroke == null) {
            
            stroke = new Stroke(source.getWorld().getRegistryKey(), settings(source).affectOtherBlocks);
            TerrainEditingSessions.startStroke(player.getUuid(), stroke);
        }
        if (stroke != null && !stroke.worldKey.equals(source.getWorld().getRegistryKey())) {
            error(source, "Нельзя продолжать мазок в другом измерении."); return 0;
        }
        int changed = 0;
        int prevX = stroke == null ? x : stroke.lastX;
        int prevZ = stroke == null ? z : stroke.lastZ;
        int steps = 1;
        if (!preview && prevX != Integer.MIN_VALUE) {
            steps = Math.min(MAX_INTERPOLATED_STAMPS, Math.max(1,
                    (int) Math.ceil(Math.hypot(x - prevX, z - prevZ) / Math.max(1, s.radius / 2.0))));
        }
        try {
            for (int i = 1; i <= steps; i++) {
                int cx = prevX == Integer.MIN_VALUE ? x : (int)Math.round(prevX + (x - prevX) * (i / (double)steps));
                int cz = prevZ == Integer.MIN_VALUE ? z : (int)Math.round(prevZ + (z - prevZ) * (i / (double)steps));
                changed += applyAt(source.getWorld(), cx, cz, s, available, preview, stroke);
                if (stroke != null && stroke.capped) break;
            }
        } finally {
            // Also release WorldChunk references when a legacy console command
            // throws. No cached chunks survive into the next server tick.
            if (stroke != null) stroke.otherToolChunks.clear();
        }
        if (stroke != null) {
            stroke.lastX = x; stroke.lastZ = z;
        }
        if (preview) info(source, "§eПросмотр: " + changed + " замен вокруг " + x + ", " + z + " (мир не изменён)");
        return changed;
    }

    
    private static int applyAt(ServerWorld world, int cx, int cz, TerrainBrushSettings s,
                               List<MaterialCandidate> available, boolean preview, Stroke stroke) {
        int halo = s.radius + s.kernel * 2 + 1;
        TerrainSnapshot snap = capture(CATALOG,world, cx, cz, halo, s);
        return applySnapshot(world, snap, s, available, preview, stroke, null);
    }

    






    static int stamp3d(ServerCommandSource source, BlockPos anchor, String faceName) {
        if (!check(source) || editorBusy(source.getPlayer().getUuid())
                || !ensureCatalog(source)) return 0;
        Direction face;
        try {
            face = Direction.valueOf(faceName.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            error(source, "Грань: up/down/north/south/east/west");
            return 0;
        }
        ServerPlayerEntity player = source.getPlayer();
        int reach = settings(source).reach;
        net.minecraft.util.math.Vec3d offset = net.minecraft.util.math.Vec3d.ofCenter(anchor).subtract(player.getEyePos());
        double forwardDepth = offset.dotProduct(player.getRotationVec(1.0f));
        
        
        if (forwardDepth <= 0 || forwardDepth > reach + 1.5 || offset.lengthSquared() > (double)MAX_REACH * MAX_REACH) {
            error(source,"Точка за пределами дальности кисти.");return 0;
        }
        ServerWorld world = source.getWorld();
        if (!world.isChunkLoaded(anchor.getX() >> 4, anchor.getZ() >> 4)) return 0;
        BlockState clicked = world.getBlockState(anchor);
        BlockPos ahead = anchor.offset(face);
        if (ahead.getY() < world.getBottomY() || ahead.getY() > world.getTopYInclusive()
                || !world.isChunkLoaded(ahead.getX() >> 4, ahead.getZ() >> 4)
                || !SurfaceSampler.safeBrushAnchor(world, anchor, clicked)) return 0;
        BlockState front=world.getBlockState(ahead);
        if (SurfaceSampler.brushSolid(world,ahead,front))return 0;
        TerrainBrushSettings s = settings(source);
        List<MaterialCandidate> available = candidates(CATALOG,world, s, face);
        if (available.isEmpty() && !s.studioTool.equals("gradient_brush") && !s.studioTool.equals("single_brush")) { error(source, "Пустая палитра; выбери блоки в G."); return 0; }
        Stroke stroke = TerrainEditingSessions.currentStroke(player.getUuid());
        if (stroke == null) {
            stroke = new Stroke(world.getRegistryKey(), s.affectOtherBlocks);
            TerrainEditingSessions.startStroke(player.getUuid(), stroke);
        }
        if (!stroke.worldKey.equals(world.getRegistryKey())) return 0;
        int steps = 1;
        BlockPos previous = stroke.last3d;
        if (previous != null && face == stroke.lastFace &&
                BrushStrokePath.connect(previous.getX(),previous.getY(),previous.getZ(),
                        anchor.getX(),anchor.getY(),anchor.getZ(),s.radius)) {
            steps = Math.min(MAX_INTERPOLATED_VOLUME_STAMPS, Math.max(1,
                    (int)Math.ceil(Math.sqrt(previous.getSquaredDistance(anchor)) / Math.max(1, s.radius))));
        } else previous = anchor;
        int changed = 0;
        for (int index = 1; index <= steps; index++) {
            double t = index / (double)steps;
            BlockPos p = new BlockPos((int)Math.round(previous.getX() + (anchor.getX() - previous.getX()) * t),
                    (int)Math.round(previous.getY() + (anchor.getY() - previous.getY()) * t),
                    (int)Math.round(previous.getZ() + (anchor.getZ() - previous.getZ()) * t));
            for(int normal=-s.radius;normal<=s.radius;normal++) {
                int halo=SurfaceSampler.volumeLayerExtent(s,normal);
                TerrainSnapshot snapshot=SurfaceSampler.captureVolumeLayer(CATALOG,world,p,face,normal,halo,s);
                if(snapshot!=null)changed+=applySnapshot(world,snapshot,s,available,false,stroke,null);
                if(stroke.capped)break;
            }
            if(stroke.capped)break;
        }
        stroke.last3d = anchor;
        stroke.lastFace = face;
        return changed;
    }

    
    /**
     * Fast server-side application for the plain block brush. Unlike color
     * filters, it does not need an RGB array, neighborhood grids, or a fresh
     * snapshot for each 3D layer. Geometry, masks, support rules and Undo still
     * use the same checks as the original brush implementation.
     */
    static int history(ServerCommandSource source) { return TerrainEditHistory.history(source); }

    static int clearHistory(ServerCommandSource source) {
        return HISTORY_COMMANDS.request(source,ru.gravityforest.terrainmorph.core.HistoryAction.CLEAR);
    }


    

    static int biomePaint(ServerCommandSource source,int x,int y,int z,String face,String id) {
        if (!check(source) || editorBusy(source.getPlayer().getUuid())) return 0;
        BiomePainter.Result result = BiomePainter.paint(source, settings(source), x, y, z, face, id);
        if (result.changed() > 0) {
            TerrainEditHistory.invalidateRedo(source);
        }
        biomeFeedback(source, result.message());
        return result.changed();
    }



    private static void biomeFeedback(ServerCommandSource source,String message) {
        UUID playerId = source.getPlayer().getUuid();
        long now = System.currentTimeMillis();
        long previous = BIOME_FEEDBACK_TIMES.getOrDefault(playerId, 0L);
        if (message.startsWith("Изменено") && now - previous < 1500L) return;
        if (message.startsWith("Без изменений") && now - previous < 2500L) return;
        BIOME_FEEDBACK_TIMES.put(playerId, now);
        info(source,"§8[TerraIDE:biome] §f"+message);
    }

    
    static int invalidateRedo(ServerCommandSource source) {
        if(check(source) && editorBusy(source.getPlayer().getUuid()))return 0;
        return TerrainEditHistory.invalidateRedo(source);
    }

    static int undo(ServerCommandSource source) {
        return HISTORY_COMMANDS.request(source,ru.gravityforest.terrainmorph.core.HistoryAction.UNDO);
    }

    static int redo(ServerCommandSource source) {
        return HISTORY_COMMANDS.request(source,ru.gravityforest.terrainmorph.core.HistoryAction.REDO);
    }

    static void info(ServerCommandSource source, String message) {
        // Emit only structured internal events. The client consumes them into
        // the editor's operation timeline and biome status, without chat spam.
        if (message.replaceAll("§[0-9a-fk-orA-FK-OR]", "").startsWith("[TerraIDE:"))
            source.sendFeedback(() -> Text.literal(message), false);
    }
    static void error(ServerCommandSource source, String message) {
        source.sendError(Text.literal(message));
    }
}
