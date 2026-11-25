package ru.gravityforest.terrainmorph.client;


final class OptionMenuChoices {
    private OptionMenuChoices() { }
    static String[] optionMenuLabels(String kind){
        return switch(kind){
            case "harmony" -> new String[]{"Аналоговая","Комплементарная","Триада","Разд. комплем.","Тетрада","Монохром"};
            case "saturation_mode" -> new String[]{"+ насыщеннее","− менее насыщенно"};
            case "temperature_mode" -> new String[]{"Теплее","Холоднее"};
            case "temperature_light" -> new String[]{"Сохранить светлоту","Свободный сдвиг"};
            case "kernel_shape" -> new String[]{"Круг","Квадрат"};
            case "brush_shape" -> new String[]{"Круг","Овал","Квадрат","Прямоугольник","Ромб"};
            case "source_mask_mode" -> MaskModeOptions.labels();
            case "gradient_mode" -> new String[]{"Продолжение","Перекрытие"};
            case "gradient_curve" -> new String[]{"Линейный","Плавный","Ускорение","Замедление","S-кривая"};
            case "nature_geology" -> ru.gravityforest.terrainmorph.core.GeologyProfile.LABELS;
            case "nature_preset" -> ru.gravityforest.terrainmorph.core.NatureSettingsProfile.quickPresetLabels();
            case "biome_select" -> new String[]{
                    "Равнины","Подсолнечн. равнины","Лес","Цветочный лес","Березняк","Тёмный лес",
                    "Тайга","Снежная тайга","Болото","Саванна","Пустыня","Джунгли",
                    "Редкие джунгли","Луга","Вишнёвая роща","Плохие земли","Каменистые пики","Снежные склоны",
                    "Река","Пляж","Замёрзшая река","Океан"};
            default -> new String[0];
        };
    }
}
