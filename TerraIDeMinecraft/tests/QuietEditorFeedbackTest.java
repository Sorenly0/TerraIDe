package ru.gravityforest.terrainmorph.client;

import ru.gravityforest.terrainmorph.core.PaintNoticePolicy;

public final class QuietEditorFeedbackTest {
    public static void main(String[] args) {
        int count=0;
        for(var group:ToolCatalog.ALL_TOOL_GROUPS)for(var tool:group) {
            String help=ToolHelp.expandedHelp(tool.title,tool.help);
            if(!help.startsWith(tool.title+" — "+tool.help))throw new AssertionError("missing tool description");
            if(help.contains("Shift: подробный режим.") || help.contains("Ctrl+Z / Ctrl+Y — история."))
                throw new AssertionError("repeated footer: "+tool.id);
            count++;
        }
        if(!PaintNoticePolicy.silentNoOp("§eTerraIDE: мазок завершён, но блоки не изменены. Проверь маски, материал и загрузку чанков."))
            throw new AssertionError("legacy no-op not suppressed");
        if(PaintNoticePolicy.showWarning("мазок завершён, но блоки не изменены."))throw new AssertionError("no-op notice");
        for(String warning:new String[]{"мазок отменён — нет прав","пропущено точек","не удалось подготовить мазок",
                "достигнут лимит изменений мазка","ошибка применения мазка","палитра материалов пуста."}) {
            if(!PaintNoticePolicy.showWarning(warning) || PaintNoticePolicy.silentNoOp("TerraIDE: "+warning))
                throw new AssertionError("lost warning: "+warning);
        }
        System.out.println("QuietEditorFeedbackTest OK: "+count+" tool descriptions; actionable warnings preserved");
    }
}
