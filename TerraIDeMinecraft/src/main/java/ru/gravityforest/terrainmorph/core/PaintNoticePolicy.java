package ru.gravityforest.terrainmorph.core;

/** Ordinary no-op strokes need no warning; actionable failures stay visible. */
public final class PaintNoticePolicy {
    private PaintNoticePolicy() { }
    public static boolean silentNoOp(String raw) {
        if(raw==null)return false;
        String plain=raw.replaceAll("§[0-9a-fk-orA-FK-OR]","").trim();
        return plain.startsWith("TerraIDE: мазок завершён, но блоки не изменены.");
    }
    public static boolean showWarning(String detail) {
        if(detail==null)return false;
        return detail.startsWith("мазок отменён")
                || detail.startsWith("пропущено")
                || detail.startsWith("не удалось подготовить мазок")
                || detail.startsWith("достигнут лимит изменений мазка")
                || detail.startsWith("ошибка применения мазка")
                || detail.startsWith("палитра материалов пуста");
    }
}
