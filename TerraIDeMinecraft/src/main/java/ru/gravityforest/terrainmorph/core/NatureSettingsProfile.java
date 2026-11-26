package ru.gravityforest.terrainmorph.core;


public final class NatureSettingsProfile {
    private NatureSettingsProfile() { }
    private static final int[] MIN = {0,0,3,0,-64,-64,0,0,2,-8};
    private static final int[] MAX = {90,100,32,100,320,320,9999,30,24,8};
    private static final String[] LOOK_LABELS = {
            "Сбалансированный", "Влажные пятна", "Меньше деталей",
            "Плавные переходы", "Больше деталей"
    };
    private static final int[][] LOOK_VALUES = {
            {52,50,20,18,11},
            {54,83,23,16,10},
            {46,56,20,15,12},
            {47,55,23,22,16},
            {53,52,19,21,10}
    };

    public static String[] quickPresetLabels() {
        return LOOK_LABELS.clone();
    }

    public static String currentLookLabel(int[] values) {
        int[] current = sanitize(values);
        for (int i = 0; i < LOOK_VALUES.length; i++) {
            int[] look = LOOK_VALUES[i];
            if (current[0] == look[0] && current[1] == look[1]
                    && current[2] == look[2] && current[3] == look[3]
                    && current[7] == look[4]) return LOOK_LABELS[i];
        }
        return "Свой";
    }

    public static int[] sanitize(int[] raw) {
        if (raw == null || raw.length != MIN.length) throw new IllegalArgumentException("10 parameters required");
        int[] result = new int[MIN.length];
        for (int i=0;i<result.length;i++) result[i] = Math.clamp(raw[i], MIN[i], MAX[i]);
        if(result[4]>result[5]) result[5]=result[4];
        return result;
    }
    


    public static int[] applyQuickPreset(int index, int[] current) {
        int[] result = sanitize(current);
        if (index < 0 || index >= LOOK_VALUES.length)
            throw new IllegalArgumentException("Unknown nature painting look: " + index);
        int[] look = LOOK_VALUES[index];
        result[0]=look[0];
        result[1]=look[1];
        result[2]=look[2];
        result[3]=look[3];
        result[7]=look[4];
        return result;
    }

    public static String format(int[] values) {
        int[] safe=sanitize(values);
        StringBuilder out=new StringBuilder();
        for(int i=0;i<safe.length;i++) {
            if(i>0)out.append(';');
            out.append(safe[i]);
        }
        return out.toString();
    }
    public static int[] parse(String line) {
        if(line==null || line.isBlank())return null;
        String[] fields=line.split(";",-1);
        if(fields.length!=MIN.length)return null;
        try {
            int[] v=new int[fields.length];
            for(int i=0;i<fields.length;i++)v[i]=Integer.parseInt(fields[i]);
            return sanitize(v);
        }catch(NumberFormatException ex){return null;}
    }
}
