package ru.gravityforest.terrainmorph.client;

import java.util.ArrayDeque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ru.gravityforest.terrainmorph.core.OperationTimeline;

public final class EditorOperationFeedback {
    private static final OperationTimeline OPERATIONS = new OperationTimeline(100);
    private static final ArrayDeque<String> RECENT_BLOCKS = new ArrayDeque<>();
    private static final Pattern FEEDBACK = Pattern.compile("^\\[(?:TerraIDE|TerraIDe):([a-z_]+)\\] (.+)$");
    private static final Pattern NUMBER = Pattern.compile("(\\d+)");
    private static String biomeFeedback = "Выбери биом и примени ПКМ. Проверка: F3 → Biome.";

    private EditorOperationFeedback() { }
    public static OperationTimeline operations() { return OPERATIONS; }
    public static ArrayDeque<String> recentBlocks() { return RECENT_BLOCKS; }
    public static String biomeFeedback() { return biomeFeedback; }
    public static void biomeRequested() { biomeFeedback = "Применение биома… ожидается ответ сервера"; }
    public static void rememberPaintBlock(String id) {
        RECENT_BLOCKS.remove(id);
        RECENT_BLOCKS.addFirst(id);
        while (RECENT_BLOCKS.size() > 64) RECENT_BLOCKS.removeLast();
    }
    public static boolean capture(String raw) {
        if (raw == null) return false;
        String clean = raw.replaceAll("§[0-9a-fk-orA-FK-OR]", "").trim();
        Matcher result = FEEDBACK.matcher(clean);
        if (!result.find()) return false;
        String toolId = result.group(1), detail = result.group(2);
        if (toolId.equals("profile")||toolId.equals("history")) return true;
        if (toolId.equals("biome")) { biomeFeedback = detail; return true; }
        if (toolId.equals("clear_history")) { OPERATIONS.clear(); return true; }
        if (toolId.equals("undo")||toolId.equals("redo")) {
            Matcher changed=NUMBER.matcher(detail);
            if(changed.find()&&Integer.parseInt(changed.group(1))>0){
                if(toolId.equals("undo"))OPERATIONS.undo();else OPERATIONS.redo();
            }
            return true;
        }
        Matcher count = NUMBER.matcher(detail);
        int number = count.find() ? Integer.parseInt(count.group(1)) : 0;
        if (number <= 0) return true;
        String abbrev = toolId.equals("single_brush") ? "КСТ" : toolId.equals("gradient_brush") ? "ГРД" :
                toolId.startsWith("nature_") ? "ПРР" : toolId.startsWith("tonal_") ? "ТОН" :
                toolId.contains("median") || toolId.contains("gaussian") || toolId.contains("mean") ? "СГЛ" : "ЦВТ";
        OPERATIONS.add(abbrev, number, detail);
        return true;
    }
}
