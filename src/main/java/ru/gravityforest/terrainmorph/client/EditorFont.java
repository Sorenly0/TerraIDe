package ru.gravityforest.terrainmorph.client;

import net.minecraft.text.Text;

public final class EditorFont {
    private static final int CACHE_SIZE = 256;
    private static final java.util.Map<String, Text> TEXT_CACHE =
            new java.util.LinkedHashMap<>(CACHE_SIZE, 0.75f, true) {
                @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Text> entry) {
                    return size() > CACHE_SIZE;
                }
            };

    private EditorFont() { }

    /** Dense controls use the native, pixel-aligned Minecraft font. Unlike a
     * scaled TrueType face, it stays legible at Minecraft's GUI scale. */
    public static Text body(String value) {
        String key="B"+value;
        Text cached=TEXT_CACHE.get(key);
        if(cached!=null)return cached;
        Text created=Text.literal(value);
        TEXT_CACHE.put(key,created);
        return created;
    }
    public static Text body(Text value) {
        return value.copy();
    }

    /** All editor labels use the standard Minecraft font for predictable width. */
    public static Text text(String value) {
        return body(value);
    }

    public static Text text(Text value) {
        return body(value);
    }
}
