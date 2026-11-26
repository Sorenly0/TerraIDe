package ru.gravityforest.terrainmorph.client;

import java.util.HashMap;
import java.util.Map;

final class EditorShortcuts {
    private EditorShortcuts() { }
    static final String[] SHORTCUT_ACTIONS={"help","nature","presets","color","import","pattern","sample","preview","balance","audit","worldview","compare"};
    static final String[] SHORTCUT_LABELS={"Открыть руководство","Вкладка Природа","Пресеты","Коррекция цвета",
            "Режим импорта","Новый природный узор","Палитра из участка","HSV · подбор","Равные доли","Анализ палитры","3D-предпросмотр","Сравнить до/после"};
    static final int[] SHORTCUT_DEFAULTS={'H','N','P','C','T','R','B','V','Q','L','O','J'};
    static final java.util.Map<String,Integer> shortcutKeys = new java.util.HashMap<>();
    static {for(int i=0;i<SHORTCUT_ACTIONS.length;i++)shortcutKeys.put(SHORTCUT_ACTIONS[i],SHORTCUT_DEFAULTS[i]);}
    static boolean matchesShortcut(String action,int key) {
        return key==shortcutKeys.getOrDefault(action,-1);
    }

}
