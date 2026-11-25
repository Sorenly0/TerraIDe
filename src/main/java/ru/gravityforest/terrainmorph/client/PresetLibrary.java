package ru.gravityforest.terrainmorph.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import java.io.Reader;
import java.io.Writer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;


public final class PresetLibrary {
    private PresetLibrary() { }
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static Path directory() {
        return FabricLoader.getInstance().getConfigDir().resolve("terrainmorph").resolve("presets");
    }
    private static String slug(String name) {
        String normalized = name.toLowerCase(java.util.Locale.ROOT).trim().replaceAll("[^\\p{L}\\p{N}_-]", "_");
        if (normalized.isBlank() || normalized.length()>64) throw new IllegalArgumentException("Имя пресета должно содержать 1–64 символа");
        return normalized;
    }
    private static Path path(String name) { return directory().resolve(slug(name)+".json"); }
    public static List<String> names() {
        if (!Files.isDirectory(directory())) return List.of();
        try (var entries = Files.list(directory())) {
            return entries.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .map(p -> p.getFileName().toString().replaceFirst("\\.json$",""))
                    .sorted().limit(150).toList();
        } catch(IOException exception) { return List.of(); }
    }
    public static void save(String name,Path currentPreferences) throws IOException {
        Properties properties = new Properties();
        try (Reader reader=Files.newBufferedReader(currentPreferences,StandardCharsets.UTF_8)) { properties.load(reader); }
        JsonObject json = new JsonObject();
        json.addProperty("format",1);
        json.addProperty("name",name);
        JsonObject values = new JsonObject();
        for(String key:properties.stringPropertyNames())values.addProperty(key,properties.getProperty(key));
        json.add("editor",values);
        Files.createDirectories(directory());
        Path dest=path(name);
        Path temp=dest.resolveSibling(dest.getFileName()+".tmp");
        try (Writer writer=Files.newBufferedWriter(temp,StandardCharsets.UTF_8)) { GSON.toJson(json,writer); }
        Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING);
    }
    public static void load(String name,Path currentPreferences) throws IOException {
        JsonObject json;
        try(Reader reader=Files.newBufferedReader(path(name),StandardCharsets.UTF_8)) {
            json=JsonParser.parseReader(reader).getAsJsonObject();
        }
        if(!json.has("format") || json.get("format").getAsInt()!=1 || !json.has("editor"))
            throw new IOException("Неподдерживаемая версия пресета");
        Properties properties=new Properties();
        for(var entry:json.getAsJsonObject("editor").entrySet()) {
            if(entry.getValue().isJsonPrimitive())properties.setProperty(entry.getKey(),entry.getValue().getAsString());
        }
        Files.createDirectories(currentPreferences.getParent());
        Path temp=currentPreferences.resolveSibling(currentPreferences.getFileName()+".tmp");
        try(Writer writer=Files.newBufferedWriter(temp,StandardCharsets.UTF_8)) {properties.store(writer,"TerrainMorph loaded preset");}
        Files.move(temp,currentPreferences,StandardCopyOption.REPLACE_EXISTING);
    }
    public static boolean delete(String name) throws IOException {return Files.deleteIfExists(path(name));}
}
