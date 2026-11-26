package ru.gravityforest.terrainmorph.core;
/** Shared command vocabulary, independent of Minecraft input. */
public enum HistoryAction {
    UNDO("undo"), REDO("redo"), CLEAR("clear-history");
    private final String command;
    HistoryAction(String command){this.command=command;}
    public String command(){return "terrainfx "+command;}
    public static HistoryAction shortcut(int key,boolean control,boolean shift){
        if(!control)return null;
        return switch(key){case 'Z' -> shift?REDO:UNDO;case 'Y' -> REDO;default -> null;};
    }
}
