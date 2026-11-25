package ru.gravityforest.terrainmorph;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.util.math.BlockPos;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import java.util.Locale;
import static net.minecraft.server.command.CommandManager.literal;
import static net.minecraft.server.command.CommandManager.argument;
import static ru.gravityforest.terrainmorph.TerrainMorphMod.*;
import static ru.gravityforest.terrainmorph.GradientPaletteCommands.*;


final class TerrainCommandTree {
    private TerrainCommandTree() { }
    static LiteralArgumentBuilder<ServerCommandSource> commands() {
        return literal("terrainfx")
                .requires(source -> source.hasPermissionLevel(2))
                .executes(ctx -> help(ctx.getSource()))
                .then(literal("help").executes(ctx -> help(ctx.getSource())))
                .then(literal("affect-other-blocks").then(argument("enabled", IntegerArgumentType.integer(0,1))
                        .executes(ctx -> configure(ctx.getSource(), "affectOtherBlocks",
                                IntegerArgumentType.getInteger(ctx,"enabled")))))
                .then(literal("fast-chunk-writes").then(argument("enabled", IntegerArgumentType.integer(0,1))
                        .executes(ctx -> configure(ctx.getSource(), "fastChunkWrites",
                                IntegerArgumentType.getInteger(ctx,"enabled")))))
                .then(literal("internal-influence").then(argument("enabled", IntegerArgumentType.integer(0,1))
                        .executes(ctx -> configure(ctx.getSource(), "internalInfluence",
                                IntegerArgumentType.getInteger(ctx,"enabled")))))
                .then(literal("height-mask").then(argument("enabled", IntegerArgumentType.integer(0,1))
                        .executes(ctx -> configure(ctx.getSource(), "heightMask",
                                IntegerArgumentType.getInteger(ctx,"enabled")))))
                .then(literal("status").executes(ctx -> status(ctx.getSource())))
                .then(literal("paint-profile").executes(ctx -> paintProfile(ctx.getSource())))
                .then(literal("begin").executes(ctx -> begin(ctx.getSource())))
                .then(literal("end").executes(ctx -> end(ctx.getSource())))
                .then(literal("stamp").then(argument("x", IntegerArgumentType.integer())
                        .then(argument("z", IntegerArgumentType.integer())
                                .executes(ctx -> stamp(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "x"),
                                        IntegerArgumentType.getInteger(ctx, "z"), false)))))
                .then(literal("preview").then(argument("x", IntegerArgumentType.integer())
                        .then(argument("z", IntegerArgumentType.integer())
                                .executes(ctx -> stamp(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "x"),
                                        IntegerArgumentType.getInteger(ctx, "z"), true)))))
                .then(literal("stamp3d").then(argument("x", IntegerArgumentType.integer())
                        .then(argument("y", IntegerArgumentType.integer())
                        .then(argument("z", IntegerArgumentType.integer())
                        .then(argument("face", StringArgumentType.word())
                                .executes(ctx -> stamp3d(ctx.getSource(),
                                        new BlockPos(IntegerArgumentType.getInteger(ctx, "x"),
                                                IntegerArgumentType.getInteger(ctx, "y"),
                                                IntegerArgumentType.getInteger(ctx, "z")),
                                        StringArgumentType.getString(ctx, "face"))))))))
                .then(pointCommand("sample3d", "sample"))
                .then(pointCommand("analyze3d", "analyze"))
                .then(pointCommand("preview3d", "preview"))
                .then(literal("undo").executes(ctx -> undo(ctx.getSource())))
                .then(literal("redo").executes(ctx -> redo(ctx.getSource())))
                .then(literal("invalidate-redo").executes(ctx -> invalidateRedo(ctx.getSource())))
                .then(literal("biome-paint")
                        .then(argument("x",IntegerArgumentType.integer())
                        .then(argument("y",IntegerArgumentType.integer())
                        .then(argument("z",IntegerArgumentType.integer())
                        .then(argument("face",StringArgumentType.word())
                        .then(argument("biome",StringArgumentType.greedyString())
                                .executes(ctx -> biomePaint(ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx,"x"),
                                        IntegerArgumentType.getInteger(ctx,"y"),
                                        IntegerArgumentType.getInteger(ctx,"z"),
                                        StringArgumentType.getString(ctx,"face"),
                                        StringArgumentType.getString(ctx,"biome")))))))))
                .then(literal("history").executes(ctx -> history(ctx.getSource())))
                .then(literal("clear-history").executes(ctx -> clearHistory(ctx.getSource())))
                .then(literal("nature")
                        .then(literal("environment").then(argument("mode", StringArgumentType.word())
                                .executes(ctx -> configureNatureEnvironment(ctx.getSource(),
                                        StringArgumentType.getString(ctx,"mode")))))
                        .then(literal("grass-mode").then(argument("mode", StringArgumentType.word())
                                .executes(ctx -> configureNatureGrass(ctx.getSource(),
                                        StringArgumentType.getString(ctx,"mode")))))
                        .then(literal("geology").then(argument("mode", StringArgumentType.word())
                                .executes(ctx -> configureNatureGeology(ctx.getSource(),
                                        StringArgumentType.getString(ctx,"mode")))))
                        .then(literal("cliff-angle").then(argument("value", IntegerArgumentType.integer(0,90))
                                .executes(ctx -> configureNature(ctx.getSource(), "angle", IntegerArgumentType.getInteger(ctx,"value")))))
                        .then(literal("moisture").then(argument("value", IntegerArgumentType.integer(0,100))
                                .executes(ctx -> configureNature(ctx.getSource(), "moisture", IntegerArgumentType.getInteger(ctx,"value")))))
                        .then(literal("patch-size").then(argument("value", IntegerArgumentType.integer(3,32))
                                .executes(ctx -> configureNature(ctx.getSource(), "patch", IntegerArgumentType.getInteger(ctx,"value")))))
                        .then(literal("detail").then(argument("value", IntegerArgumentType.integer(0,100))
                                .executes(ctx -> configureNature(ctx.getSource(), "detail", IntegerArgumentType.getInteger(ctx,"value")))))
                        .then(literal("min-y").then(argument("value", IntegerArgumentType.integer(-64,320))
                                .executes(ctx -> configureNature(ctx.getSource(), "minY", IntegerArgumentType.getInteger(ctx,"value")))))
                        .then(literal("max-y").then(argument("value", IntegerArgumentType.integer(-64,320))
                                .executes(ctx -> configureNature(ctx.getSource(), "maxY", IntegerArgumentType.getInteger(ctx,"value")))))
                        .then(literal("seed").then(argument("value", IntegerArgumentType.integer(0,9999))
                                .executes(ctx -> configureNature(ctx.getSource(), "seed", IntegerArgumentType.getInteger(ctx,"value")))))
                        .then(literal("feather").then(argument("value", IntegerArgumentType.integer(0,30))
                                .executes(ctx -> configureNature(ctx.getSource(), "feather", IntegerArgumentType.getInteger(ctx,"value")))))
                        .then(literal("strata-thickness").then(argument("value", IntegerArgumentType.integer(2,24))
                                .executes(ctx -> configureNature(ctx.getSource(), "strata", IntegerArgumentType.getInteger(ctx,"value")))))
                        .then(literal("strata-tilt").then(argument("value", IntegerArgumentType.integer(-8,8))
                                .executes(ctx -> configureNature(ctx.getSource(), "tilt", IntegerArgumentType.getInteger(ctx,"value"))))))
                .then(literal("falling-foundation").then(argument("mode",StringArgumentType.word())
                        .executes(ctx -> setFallingFoundation(ctx.getSource(),StringArgumentType.getString(ctx,"mode")))))
                .then(literal("source-mask").then(argument("name",StringArgumentType.word())
                        .executes(ctx -> setSeparateMask(ctx.getSource(),true,StringArgumentType.getString(ctx,"name")))))
                .then(literal("source-block")
                        .then(literal("clear").executes(ctx -> sourceBlock(ctx.getSource(),"clear","")))
                        .then(literal("add").then(argument("block",StringArgumentType.greedyString())
                                .executes(ctx -> sourceBlock(ctx.getSource(),"add",StringArgumentType.getString(ctx,"block")))))
                        .then(literal("remove").then(argument("block",StringArgumentType.greedyString())
                                .executes(ctx -> sourceBlock(ctx.getSource(),"remove",StringArgumentType.getString(ctx,"block"))))))
                .then(literal("source-group")
                        .then(literal("add").then(argument("category",StringArgumentType.word())
                                .executes(ctx -> maskGroup(ctx.getSource(),true,true,StringArgumentType.getString(ctx,"category")))))
                        .then(literal("remove").then(argument("category",StringArgumentType.word())
                                .executes(ctx -> maskGroup(ctx.getSource(),true,false,StringArgumentType.getString(ctx,"category"))))))
                .then(literal("target-group")
                        .then(literal("add").then(argument("category",StringArgumentType.word())
                                .executes(ctx -> maskGroup(ctx.getSource(),false,true,StringArgumentType.getString(ctx,"category")))))
                        .then(literal("remove").then(argument("category",StringArgumentType.word())
                                .executes(ctx -> maskGroup(ctx.getSource(),false,false,StringArgumentType.getString(ctx,"category"))))))
                .then(literal("target-block")
                        .then(literal("clear").executes(ctx -> maskBlock(ctx.getSource(),false,"clear","")))
                        .then(literal("add").then(argument("block",StringArgumentType.greedyString())
                                .executes(ctx -> maskBlock(ctx.getSource(),false,"add",StringArgumentType.getString(ctx,"block")))))
                        .then(literal("remove").then(argument("block",StringArgumentType.greedyString())
                                .executes(ctx -> maskBlock(ctx.getSource(),false,"remove",StringArgumentType.getString(ctx,"block"))))))
                .then(literal("target-mask").then(argument("name",StringArgumentType.word())
                        .executes(ctx -> setSeparateMask(ctx.getSource(),false,StringArgumentType.getString(ctx,"name")))))
                .then(literal("mask").then(argument("name", StringArgumentType.word())
                        .executes(ctx -> paintMask(ctx.getSource(),StringArgumentType.getString(ctx,"name")))))
                .then(literal("gradient")
                    .then(literal("limit").then(argument("value", IntegerArgumentType.integer(24, 96))
                            .executes(ctx -> gradientLimit(ctx.getSource(), IntegerArgumentType.getInteger(ctx,"value")))))
                    .then(literal("category").then(argument("name", StringArgumentType.word())
                            .executes(ctx -> gradientCategory(ctx.getSource(), StringArgumentType.getString(ctx,"name")))))
                    .then(literal("mode").then(argument("name", StringArgumentType.word())
                            .executes(ctx -> gradientMode(ctx.getSource(), StringArgumentType.getString(ctx,"name")))))
                    .then(literal("curve").then(argument("name", StringArgumentType.word())
                            .executes(ctx -> gradientCurve(ctx.getSource(), StringArgumentType.getString(ctx,"name")))))
                    .then(literal("softness").then(argument("value", IntegerArgumentType.integer(0, 100))
                            .executes(ctx -> gradientSoftness(ctx.getSource(), IntegerArgumentType.getInteger(ctx,"value")))))
                    .then(literal("weights").then(argument("values", StringArgumentType.greedyString())
                            .executes(ctx -> gradientWeights(ctx.getSource(), StringArgumentType.getString(ctx,"values")))))
                    .then(literal("add").then(argument("block", StringArgumentType.greedyString())
                            .executes(ctx -> gradientAdd(ctx.getSource(), StringArgumentType.getString(ctx,"block")))))
                    .then(literal("remove").then(argument("index", IntegerArgumentType.integer(0, ru.gravityforest.terrainmorph.core.GradientLimit.MAX - 1))
                            .executes(ctx -> gradientRemove(ctx.getSource(), IntegerArgumentType.getInteger(ctx,"index")))))
                    .then(literal("move").then(argument("from", IntegerArgumentType.integer(0, ru.gravityforest.terrainmorph.core.GradientLimit.MAX - 1))
                            .then(argument("to", IntegerArgumentType.integer(0, ru.gravityforest.terrainmorph.core.GradientLimit.MAX - 1))
                                    .executes(ctx -> gradientMove(ctx.getSource(),
                                            IntegerArgumentType.getInteger(ctx,"from"),
                                            IntegerArgumentType.getInteger(ctx,"to"))))))
                    .then(literal("clear").executes(ctx -> gradientClear(ctx.getSource())))
                    .then(literal("new").executes(ctx -> gradientNew(ctx.getSource()))))
                .then(literal("radius").then(argument("value", IntegerArgumentType.integer(1, MAX_RADIUS))
                        .executes(ctx -> configure(ctx.getSource(), "radius", IntegerArgumentType.getInteger(ctx, "value")))))
                .then(literal("brush-shape").then(argument("shape", StringArgumentType.word())
                        .executes(ctx -> setBrushShape(ctx.getSource(),StringArgumentType.getString(ctx,"shape")))))
                .then(literal("brush-height").then(argument("value", IntegerArgumentType.integer(1, MAX_RADIUS))
                        .executes(ctx -> configure(ctx.getSource(), "brushHeight",IntegerArgumentType.getInteger(ctx,"value")))))
                .then(literal("reach").then(argument("value", IntegerArgumentType.integer(8, MAX_REACH))
                        .executes(ctx -> configure(ctx.getSource(), "reach", IntegerArgumentType.getInteger(ctx, "value")))))
                .then(literal("kernel").then(argument("value", IntegerArgumentType.integer(1, 3))
                        .executes(ctx -> configure(ctx.getSource(), "kernel", IntegerArgumentType.getInteger(ctx, "value")))))
                .then(literal("depth").then(argument("value", IntegerArgumentType.integer(1,16))
                        .executes(ctx -> configure(ctx.getSource(), "depth", IntegerArgumentType.getInteger(ctx,"value")))))
                .then(literal("strength").then(argument("value", IntegerArgumentType.integer(0, 100))
                        .executes(ctx -> configure(ctx.getSource(), "strength", IntegerArgumentType.getInteger(ctx, "value")))))
                .then(literal("slope").then(argument("value", IntegerArgumentType.integer(0, 8))
                        .executes(ctx -> configure(ctx.getSource(), "slope", IntegerArgumentType.getInteger(ctx, "value")))))
                .then(literal("operation").then(argument("name", StringArgumentType.word())
                        .suggests((ctx, b) -> {
                            for (RgbFilter.Operation op : RgbFilter.Operation.values()) b.suggest(op.name().toLowerCase(Locale.ROOT));
                            return b.buildFuture();
                        }).executes(ctx -> operation(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(literal("paint-block").then(argument("block", StringArgumentType.greedyString())
                        .executes(ctx -> selectPaintBlock(ctx.getSource(),StringArgumentType.getString(ctx,"block")))))
                .then(literal("studio").then(argument("mode", StringArgumentType.word())
                        .executes(ctx -> studio(ctx.getSource(), "tool", StringArgumentType.getString(ctx, "mode")))))
                .then(literal("harmony").then(argument("mode", StringArgumentType.word())
                        .executes(ctx -> studio(ctx.getSource(), "harmony", StringArgumentType.getString(ctx, "mode")))))
                .then(literal("saturation-mode").then(argument("mode", StringArgumentType.word())
                        .executes(ctx -> studio(ctx.getSource(),"saturationMode",StringArgumentType.getString(ctx,"mode")))))
                .then(literal("saturation-steps").then(argument("value",IntegerArgumentType.integer(1,4))
                        .executes(ctx -> configure(ctx.getSource(),"saturationSteps",IntegerArgumentType.getInteger(ctx,"value")))))
                .then(literal("temperature-light").then(argument("mode",StringArgumentType.word())
                        .executes(ctx -> studio(ctx.getSource(),"temperatureLight",StringArgumentType.getString(ctx,"mode")))))
                .then(literal("kernel-shape").then(argument("mode",StringArgumentType.word())
                        .executes(ctx -> studio(ctx.getSource(),"kernelShape",StringArgumentType.getString(ctx,"mode")))))
                .then(literal("temperature").then(argument("mode", StringArgumentType.word())
                        .executes(ctx -> studio(ctx.getSource(), "temperature", StringArgumentType.getString(ctx, "mode")))))
                .then(literal("family").then(argument("mode", StringArgumentType.word())
                        .executes(ctx -> studio(ctx.getSource(), "family", StringArgumentType.getString(ctx, "mode")))))
                .then(literal("source").then(argument("mode", StringArgumentType.word())
                        .suggests((ctx, b) -> { b.suggest("terrain"); b.suggest("all"); return b.buildFuture(); })
                        .executes(ctx -> source(ctx.getSource(), StringArgumentType.getString(ctx, "mode")))))
                .then(literal("palette")
                        .then(literal("mode").then(argument("mode", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    b.suggest("safe"); b.suggest("natural"); b.suggest("all"); b.suggest("custom");
                                    return b.buildFuture();
                                }).executes(ctx -> paletteMode(ctx.getSource(), StringArgumentType.getString(ctx, "mode")))))
                        .then(literal("add").then(argument("block", StringArgumentType.greedyString())
                                .executes(ctx -> paletteAdd(ctx.getSource(), StringArgumentType.getString(ctx, "block")))))
                        .then(literal("remove").then(argument("block", StringArgumentType.greedyString())
                                .executes(ctx -> paletteRemove(ctx.getSource(), StringArgumentType.getString(ctx, "block")))))
                        .then(literal("clear").executes(ctx -> paletteClear(ctx.getSource()))))
                .then(literal("catalog")
                        .then(literal("export").executes(ctx -> export(ctx.getSource())))
                        .then(literal("reload").executes(ctx -> reload(ctx.getSource()))));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> pointCommand(String label, String action) {
        return literal(label).then(argument("x", IntegerArgumentType.integer())
                .then(argument("y", IntegerArgumentType.integer())
                .then(argument("z", IntegerArgumentType.integer())
                .then(argument("face", StringArgumentType.word())
                        .executes(ctx -> inspect3d(ctx.getSource(), action,
                                new BlockPos(IntegerArgumentType.getInteger(ctx, "x"),
                                        IntegerArgumentType.getInteger(ctx, "y"),
                                        IntegerArgumentType.getInteger(ctx, "z")),
                                StringArgumentType.getString(ctx, "face")))))));
    }
}
