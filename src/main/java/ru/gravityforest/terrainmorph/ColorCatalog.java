package ru.gravityforest.terrainmorph;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


public final class ColorCatalog {
    private final Map<Block, Integer> colors = new java.util.IdentityHashMap<>();
    private final Map<Block,int[]> faceColors=new java.util.IdentityHashMap<>();
    private List<Entry> cachedEntries;
    private final Path directory = FabricLoader.getInstance().getConfigDir().resolve("terrainmorph");

    public record Entry(Block block, int color, String id) { }

    public int reload(ServerWorld world) throws IOException {
        Files.createDirectories(directory);
        colors.clear();faceColors.clear();cachedEntries=null;
        for (Block block : Registries.BLOCK) {
            BlockState state = block.getDefaultState();
            int rgb;
            try {
                rgb = state.getMapColor(world, BlockPos.ORIGIN).color & 0xFFFFFF;
            } catch (Exception exception) {
                rgb = 0x808080;
            }
            colors.put(block, rgb);
        }
        
        for (String filename : List.of("texture_palette.csv", "palette_overrides.csv")) {
            Path overrides = directory.resolve(filename);
            if (!Files.isRegularFile(overrides)) continue;
            for (String line : Files.readAllLines(overrides, StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("#") || line.startsWith("block_id")) continue;
                String[] parts = line.split(",", -1);
                if (parts.length < 2) continue;
                try {
                    Identifier id = Identifier.tryParse(parts[0].trim());
                    if (id == null || !Registries.BLOCK.containsId(id)) continue;
                    int rgb = Integer.parseInt(parts[1].trim().replace("#", ""), 16);
                    if (rgb < 0 || rgb > 0xFFFFFF) continue;
                    Block block=Registries.BLOCK.get(id);
                    colors.put(block, rgb);
                    if(filename.equals("texture_palette.csv") && parts.length>=6) {
                        try {faceColors.put(block,new int[]{
                                Integer.parseInt(parts[3].trim(),16),
                                Integer.parseInt(parts[4].trim(),16),
                                Integer.parseInt(parts[5].trim(),16)});
                        } catch(NumberFormatException ignored) { }
                    }
                } catch (NumberFormatException ignored) { }
            }
        }
        return colors.size();
    }

    public int color(Block block) { return colors.getOrDefault(block, 0x808080); }
    public int color(Block block,Direction face) {
        int[] colors=faceColors.get(block);
        if(colors==null||face==null)return color(block);
        return switch(face){case UP->colors[0];case DOWN->colors[2];default->colors[1];};
    }

    public int export() throws IOException {
        Files.createDirectories(directory);
        List<String> lines = new ArrayList<>();
        lines.add("block_id,hex_rgb,red_0_255,green_0_255,blue_0_255");
        for (Entry e : entries()) {
            int c = e.color();
            lines.add(e.id() + ",#" + String.format(Locale.ROOT, "%06X", c) + ","
                    + ((c >> 16) & 255) + "," + ((c >> 8) & 255) + "," + (c & 255));
        }
        Files.write(directory.resolve("global_palette_export.csv"), lines, StandardCharsets.UTF_8);
        return lines.size() - 1;
    }

    public List<Entry> entries() {
        if(cachedEntries==null) cachedEntries=colors.entrySet().stream()
                .map(e -> new Entry(e.getKey(),e.getValue(),Registries.BLOCK.getId(e.getKey()).toString()))
                .sorted(Comparator.comparing(Entry::id)).toList();
        return cachedEntries;
    }

    


    public static boolean isDefaultSafe(Block block) {
        String id = Registries.BLOCK.getId(block).getPath();
        return !id.contains("glazed_terracotta")
                && !id.contains("concrete_powder")
                && !id.contains("shulker_box")
                && !id.contains("ore")
                && !id.contains("infested")
                && !id.contains("sponge")
                && !id.contains("command_block")
                && !id.contains("structure_block")
                && !id.contains("spawner")
                && !id.contains("slime_block")
                && !id.contains("honey_block");
    }

    
    private static final java.util.concurrent.ConcurrentHashMap<Block,Boolean> NATURAL_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    public static boolean isNatural(Block block) {
        return NATURAL_CACHE.computeIfAbsent(block,ColorCatalog::computeNatural);
    }

    private static boolean computeNatural(Block block) {
        String id = Registries.BLOCK.getId(block).getPath();
        if (id.contains("glazed_terracotta") || id.contains("_stairs") || id.contains("_slab") || id.contains("_wall")
                || id.contains("_button") || id.contains("_pressure_plate")
                || id.contains("ore") || id.contains("infested")
                || id.contains("_bricks") || id.equals("barrier")
                || id.contains("bedrock") || id.contains("command_block")) return false;
        return id.equals("stone") || id.equals("tuff") || id.equals("andesite")
                || id.equals("diorite") || id.equals("granite") || id.equals("calcite")
                || id.equals("basalt") || id.equals("smooth_basalt") || id.equals("blackstone")
                || id.equals("netherrack") || id.equals("end_stone")
                || id.equals("cobblestone") || id.equals("mossy_cobblestone")
                || id.equals("grass_block") || id.equals("podzol") || id.equals("mycelium")
                || id.equals("dirt") || id.equals("coarse_dirt") || id.equals("rooted_dirt")
                || id.equals("moss_block") || id.equals("mud") || id.equals("packed_mud")
                || id.equals("clay") || id.equals("gravel") || id.equals("sand")
                || id.equals("sandstone") || id.equals("red_sandstone")
                || id.equals("smooth_sandstone") || id.equals("cut_sandstone")
                || id.equals("smooth_red_sandstone") || id.equals("cut_red_sandstone")
                || id.equals("red_sand") || id.equals("snow_block") || id.equals("terracotta")
                || id.equals("dripstone_block") || id.equals("deepslate")
                || id.equals("cobbled_deepslate") || id.equals("polished_tuff")
                || id.endsWith("_terracotta");
    }
}
