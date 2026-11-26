package ru.gravityforest.terrainmorph.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Replaces only the standard F3 Display resolution while TerraIDE renders 3D. */
public final class EditorDebugResolution {
    private static final Pattern DISPLAY_SIZE = Pattern.compile(
            "(?i)(\\bDisplay\\s*:\\s*)\\d+\\s*[x×]\\s*\\d+");

    private EditorDebugResolution() { }

    public static String replaceDisplayResolution(String original, int width, int height) {
        if (original == null || width <= 0 || height <= 0) return original;
        Matcher match = DISPLAY_SIZE.matcher(original);
        if (!match.find()) return original;
        return match.replaceFirst(Matcher.quoteReplacement(match.group(1) + width + "x" + height));
    }
}
