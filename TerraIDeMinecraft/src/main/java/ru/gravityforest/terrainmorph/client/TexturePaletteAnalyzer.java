package ru.gravityforest.terrainmorph.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;


public final class TexturePaletteAnalyzer {
    private TexturePaletteAnalyzer() { }
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static final Map<String,Integer> COLORS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String,Double> VARIATION = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String,int[]> FACE_COLORS = new java.util.concurrent.ConcurrentHashMap<>();
    public static Integer color(String id, Direction face) {
        int[] value=FACE_COLORS.get(id);
        if(value==null||face==null)return color(id);
        int rgb=switch(face){case UP->value[0];case DOWN->value[2];default->value[1];};
        return rgb<0?color(id):rgb;
    }
    public static double variation(String id) { return VARIATION.getOrDefault(id,0.3); }
    private static final Path OUTPUT = FabricLoader.getInstance().getConfigDir()
            .resolve("terrainmorph/texture_palette.csv");
    private static volatile String status = "Цвета текстур ещё не рассчитаны";
    private static volatile long revision;
    public static long revision() { return revision; }

    public static String status() { return status; }
    public static Integer color(String blockId) { return COLORS.get(blockId); }
    public static boolean running() { return RUNNING.get(); }

    public static void loadSaved() {
        if (!Files.isRegularFile(OUTPUT)) return;
        try {
            for (String line : Files.readAllLines(OUTPUT, StandardCharsets.UTF_8)) {
                String[] parts = line.split(",", -1);
                if (parts.length < 2 || parts[0].equals("block_id")) continue;
                try { COLORS.put(parts[0], Integer.parseInt(parts[1].replace("#", ""), 16));
                      if(parts.length>=3) VARIATION.put(parts[0],Double.parseDouble(parts[2]));
                      if(parts.length>=6) FACE_COLORS.put(parts[0],new int[]{Integer.parseInt(parts[3],16),Integer.parseInt(parts[4],16),Integer.parseInt(parts[5],16)}); }
                catch (NumberFormatException ignored) { }
            }
            revision++;
            status = "Загружено цветов: " + COLORS.size();
        } catch (IOException exception) { status = "Не удалось открыть сохранённую палитру"; }
    }

    public static void scan(MinecraftClient client, TextureColorMath.Statistic statistic) {
        if (!RUNNING.compareAndSet(false, true)) return;
        ResourceManager resources = client.getResourceManager();
        List<Identifier> blocks = new ArrayList<>();
        Registries.BLOCK.getIds().forEach(blocks::add);
        status = "Анализ текстур: запуск...";
        CompletableFuture.runAsync(() -> {
            Map<String,Integer> colors = new LinkedHashMap<>();
            Map<String,Double> variations = new LinkedHashMap<>();
            Map<String,int[]> faces = new LinkedHashMap<>();
            try {
                int processed = 0;
                for (Identifier id : blocks) {
                    Analysis result = analyzeBlock(resources, id, statistic);
                    if (result.rgb() >= 0) { colors.put(id.toString(), result.rgb()); variations.put(id.toString(),result.variation());faces.put(id.toString(),result.faceRgb()); }
                    processed++;
                    if (processed % 100 == 0) status = "Текстуры: " + processed + "/" + blocks.size();
                }
                Files.createDirectories(OUTPUT.getParent());
                Path temp = OUTPUT.resolveSibling("texture_palette.tmp");
                List<String> lines = new ArrayList<>();
                lines.add("block_id,hex_rgb,texture_variation,top_rgb,side_rgb,bottom_rgb");
                for (Map.Entry<String,Integer> entry : colors.entrySet()) {
                    lines.add(entry.getKey() + ",#" + String.format(Locale.ROOT, "%06X", entry.getValue()) + "," + String.format(Locale.ROOT,"%.5f",variations.getOrDefault(entry.getKey(),0.3)) +
                        String.format(Locale.ROOT,",%06X,%06X,%06X",faces.get(entry.getKey())[0],faces.get(entry.getKey())[1],faces.get(entry.getKey())[2]));
                }
                Files.write(temp, lines, StandardCharsets.UTF_8);
                try { Files.move(temp, OUTPUT, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
                catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(temp, OUTPUT, StandardCopyOption.REPLACE_EXISTING);
                }
                COLORS.clear();
                COLORS.putAll(colors);
                VARIATION.clear(); VARIATION.putAll(variations);
                FACE_COLORS.clear(); FACE_COLORS.putAll(faces);
                revision++;
                status = "Готово: " + colors.size() + "/" + blocks.size() + " блоков";
                client.execute(() -> {
                    
                    if (client.isInSingleplayer()) TerrainMorphClient.send(client, "terrainfx catalog reload");
                });
            } catch (Exception ex) { status = "Ошибка сканирования: " + ex.getClass().getSimpleName() + " " + ex.getMessage(); }
            finally { RUNNING.set(false); }
        });
    }

    private record Analysis(int rgb,double variation,int[] faceRgb) { }
    private static Analysis analyzeBlock(ResourceManager resources, Identifier id, TextureColorMath.Statistic statistic) {
        
        
        String name = id.getPath();
        if (name.equals("grass_block") || name.equals("short_grass") || name.equals("tall_grass")
                || name.equals("fern") || name.equals("large_fern") || name.equals("vine")
                || name.equals("lily_pad") || name.endsWith("_leaves")) return new Analysis(-1,0,new int[]{-1,-1,-1});
        List<Identifier> models = new ArrayList<>();
        Identifier stateResource = Identifier.of(id.getNamespace(), "blockstates/" + id.getPath() + ".json");
        JsonObject state = json(resources, stateResource);
        if (state != null) {
            JsonObject variants = object(state, "variants");
            if (variants != null) {
                JsonElement defaultVariant = variants.get("");
                if (defaultVariant == null && !variants.entrySet().isEmpty()) defaultVariant = variants.entrySet().iterator().next().getValue();
                modelsFrom(defaultVariant, models);
            }
            JsonArray multipart = array(state, "multipart");
            if (multipart != null) for (JsonElement item : multipart) {
                if (item.isJsonObject()) modelsFrom(item.getAsJsonObject().get("apply"), models);
                if (models.size() >= 5) break;
            }
        }
        if (models.isEmpty()) models.add(Identifier.of(id.getNamespace(), "block/" + id.getPath()));
        TextureColorMath.Accumulator accumulator = new TextureColorMath.Accumulator();
        Set<Identifier> textureIds = new LinkedHashSet<>();
        Set<Identifier> topIds=new HashSet<>(),sideIds=new HashSet<>(),bottomIds=new HashSet<>();
        for (Identifier model : models) {
            Map<String,String> textures = new LinkedHashMap<>();
            loadModelTextures(resources, model, textures, new HashSet<>(), 0);
            for (Map.Entry<String,String> entry : textures.entrySet()) {
                String resolved = resolve(entry.getValue(), textures);
                if (resolved == null) continue;
                Identifier texture = Identifier.tryParse(resolved);
                if(texture!=null) {
                    String key=entry.getKey().toLowerCase(Locale.ROOT);
                    if(key.contains("top")||key.equals("up")||key.equals("end"))topIds.add(texture);
                    if(key.contains("side")||key.equals("north")||key.equals("east")||key.equals("west")||key.equals("south"))sideIds.add(texture);
                    if(key.contains("bottom")||key.equals("down"))bottomIds.add(texture);
                    if(textureIds.add(texture) && textureIds.size()>=12)break;
                }
            }
            if (textureIds.size() >= 12) break;
        }
        if (textureIds.isEmpty()) textureIds.add(Identifier.of(id.getNamespace(), "block/" + id.getPath()));
        double sumVariation=0; int imageCount=0;
        TextureColorMath.Accumulator top=new TextureColorMath.Accumulator(),
                side=new TextureColorMath.Accumulator(),bottom=new TextureColorMath.Accumulator();
        for (Identifier tex : textureIds) {
            Identifier resourceId = Identifier.of(tex.getNamespace(), "textures/" + tex.getPath() + ".png");
            try {
                Optional<Resource> resource = resources.getResource(resourceId);
                if (resource.isEmpty()) continue;
                try (InputStream stream = resource.get().getInputStream()) {
                    BufferedImage image = ImageIO.read(stream);
                    if (image != null) {
                        accumulator.add(image);
                        if(topIds.contains(tex))top.add(image);
                        if(sideIds.contains(tex))side.add(image);
                        if(bottomIds.contains(tex))bottom.add(image);
                        sumVariation+=TextureVariation.variation(image); imageCount++;
                    }
                }
            } catch (IOException | IllegalArgumentException ignored) { }
        }
        int rgb=accumulator.color(statistic);
        return new Analysis(rgb,imageCount==0?0.3:sumVariation/imageCount,
                new int[]{top.color(statistic)<0?rgb:top.color(statistic),
                          side.color(statistic)<0?rgb:side.color(statistic),
                          bottom.color(statistic)<0?rgb:bottom.color(statistic)});
    }

    private static void modelsFrom(JsonElement value, List<Identifier> output) {
        if (value == null || value.isJsonNull()) return;
        if (value.isJsonArray()) {
            
            JsonArray array = value.getAsJsonArray();
            if (!array.isEmpty()) modelsFrom(array.get(0), output);
        } else if (value.isJsonObject()) {
            JsonElement model = value.getAsJsonObject().get("model");
            if (model != null && model.isJsonPrimitive()) {
                Identifier id = Identifier.tryParse(model.getAsString());
                if (id != null && !output.contains(id)) output.add(id);
            }
        }
    }

    private static void loadModelTextures(ResourceManager resources, Identifier model,
                                          Map<String,String> textures, Set<Identifier> visited, int depth) {
        if (depth > 15 || !visited.add(model)) return;
        JsonObject json = json(resources, Identifier.of(model.getNamespace(), "models/" + model.getPath() + ".json"));
        if (json == null) return;
        JsonElement parent = json.get("parent");
        if (parent != null && parent.isJsonPrimitive()) {
            Identifier parentId = Identifier.tryParse(parent.getAsString());
            if (parentId != null) loadModelTextures(resources, parentId, textures, visited, depth + 1);
        }
        JsonObject object = object(json, "textures");
        if (object != null) for (Map.Entry<String,JsonElement> entry : object.entrySet()) {
            if (entry.getValue().isJsonPrimitive()) textures.put(entry.getKey(), entry.getValue().getAsString());
        }
    }

    private static String resolve(String texture, Map<String,String> textures) {
        Set<String> visited = new HashSet<>();
        while (texture.startsWith("#")) {
            if (!visited.add(texture)) return null;
            texture = textures.get(texture.substring(1));
            if (texture == null) return null;
        }
        return texture;
    }

    private static JsonObject json(ResourceManager resources, Identifier id) {
        try {
            Optional<Resource> resource = resources.getResource(id);
            if (resource.isEmpty()) return null;
            try (InputStreamReader reader = new InputStreamReader(resource.get().getInputStream(), StandardCharsets.UTF_8)) {
                JsonElement element = JsonParser.parseReader(reader);
                return element.isJsonObject() ? element.getAsJsonObject() : null;
            }
        } catch (Exception ignored) { return null; }
    }
    private static JsonObject object(JsonObject parent, String key) {
        JsonElement e = parent.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }
    private static JsonArray array(JsonObject parent, String key) {
        JsonElement e = parent.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : null;
    }
}
