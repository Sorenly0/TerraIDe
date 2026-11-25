package ru.gravityforest.terrainmorph.client;

import ru.gravityforest.terrainmorph.core.BrushFootprint;

final class ToolSliderCatalog {
    private ToolSliderCatalog() { }

    static boolean isNeighborTool(String tool) {
        return switch (tool) {
            case "tonal_median", "tonal_erode", "tonal_dilate", "tonal_open", "tonal_close",
                 "material_median", "gradient", "rgb_median", "rgb_mean", "rgb_gaussian", "blend_scatter" -> true;
            default -> false;
        };
    }

    // Fixed-block and gradient brushes do not use the sampled neighbour colors.
    static boolean usesNeighbourSamples(String tool) {
        return !"single_brush".equals(tool) && !"gradient_brush".equals(tool)
                && !"biome_brush".equals(tool);
    }

    static boolean isDiscreteTool(String tool) {
        return switch (tool) {
            case "tonal_dark", "tonal_light", "saturation", "material_median" -> true;
            default -> false;
        };
    }

    static int[] activeSliders(String tool, String category, String brushShape) {

        if (tool.equals("biome_brush"))return withShapeHeight(new int[]{0,1},brushShape);
        if (category.equals("Природа")) {
            int[] extra = switch(tool) {
                case "nature_cliff" -> new int[]{7,9,10,14};
                case "nature_transition" -> new int[]{7,9,14,8};
                case "nature_forest", "nature_grass" -> new int[]{8,9,10,13};
                case "nature_moss" -> new int[]{8,9,10};
                case "nature_shore" -> new int[]{8,9,10};
                case "nature_talus" -> new int[]{7,9,13};
                case "nature_strata" -> new int[]{15,16,9,13};
                case "nature_weather" -> new int[]{8,10,9};
                default -> new int[]{9,10};
            };
            int[] common=withShapeHeight(new int[]{0,1,2},brushShape);
            int[] result=new int[common.length+extra.length];
            System.arraycopy(common,0,result,0,common.length);
            System.arraycopy(extra,0,result,common.length,extra.length);
            return result;
        }
        int[] special=switch(tool) {
            case "tonal_dark","tonal_light","single_brush","gradient_brush" -> new int[0];
            case "saturation" -> new int[]{6};
            case "temperature","harmony","tone","rgb_contrast","rgb_brighten","rgb_darken" -> new int[0];
            case "material_median","tonal_median","tonal_erode","tonal_dilate","tonal_open","tonal_close" -> new int[]{3,5};
            case "gradient","rgb_median","rgb_mean","rgb_gaussian","blend_scatter" -> new int[]{3,5};
            default -> new int[]{2};
        };
        int[] common=withShapeHeight(isDiscreteTool(tool)?new int[]{0,1}:new int[]{0,1,2},brushShape);
        int[] out=java.util.Arrays.copyOf(common,common.length+special.length);
        System.arraycopy(special,0,out,common.length,special.length);
        return out;
    }

    static String detailedSliderHelp(int index, String tool, String brushShape, String toolName) {
        String general = sliderName(index,brushShape) + ": " + sliderHint(index,tool) + ".";
        String context = switch (tool) {
            case "tonal_dark" -> "Затемнение ищет только реальные блоки; предел разницы OKLab L равен 0.105. Если промежуточного материала нет, поверхность остаётся неизменной — это защита от внезапно чёрного оттенка.";
            case "tonal_light" -> "Осветление ограничивает скачок OKLab L значением 0.105, поэтому не перескакивает через всю палитру к белому. Количество шагов зависит от доступных материалов.";
            case "gradient_brush" -> "В режиме «Продолжать» порядок цветов зависит от пройденного кистью пути; «Перекрывать» рисует локальную радиальную ступень. Палитра открывается кнопкой «Градиент» в настройках кисти.";
            case "saturation" -> "Цветность измеряется в OKLab. Это не яркость: более насыщенный материал может иметь почти ту же светлоту. Если оттенка в разрешённом семействе нет, переход пропускается.";
            case "temperature" -> "Температура подбирает реальный материал в направлении тёплого или холодного оттенка. Сохранение светлоты ограничивает резкие перепады яркости.";
            case "harmony" -> "Управляет предпочтением родственных или контрастных оттенков относительно выбранного образца. Это поиск среди допустимых блоков, а не изменение текстуры.";
            case "rgb_median" -> "Красный, зелёный и синий каналы сортируются независимо; для каждого берётся медиана. Получившийся RGB затем сопоставляется с разрешёнными реальными блоками.";
            case "rgb_mean" -> "Одинаково усредняет цвета доступных соседних клеток. Большое ядро устраняет шум, но может сглаживать выразительные природные границы.";
            case "rgb_gaussian" -> "Цвет ближайших блоков влияет сильнее, дальних слабее. Чем больше ядро и сила, тем шире участок сглаживания; итог зависит от наличия подходящих блоков.";
            case "blend_scatter" -> "Рассеивает соседние материалы около существующей границы; слишком высокая плотность создаёт мелкую рябь, поэтому для земли лучше крупные редкие пятна.";
            case "tonal_erode", "tonal_dilate", "tonal_open", "tonal_close" -> "Морфологическая операция работает с цветом занятых клеток, а не удаляет блоки. Ядро задаёт масштаб деталей, допуск рельефа защищает скальные обрывы.";
            case "nature_cliff" -> "На крутых стенках больше пород, на пологих участках — переходов к почве. Высотный диапазон не позволяет менять другие уровни горы.";
            case "nature_grass" -> "Режимы: естественный и густой. Каменные обрывы защищены; в пустынях и снежных биомах используются климатически подходящие почвенные материалы.";
            case "nature_forest" -> "Тип почвы зависит от выбранной среды. Подзол — в тайге, трава — на равнинах, песок — в пустыне; мох ограничен влажными участками. Большой размер пятен помогает избежать разрозненных ярко-зелёных точек.";
            case "nature_moss" -> "Влажность и углубления влияют на склонность к мху, но рисунок остаётся художественным, а не физической симуляцией водообмена.";
            case "nature_shore" -> "Берег ищет только воду в загруженных чанках. Сухие участки вне зоны влияния воды должны оставаться нетронутыми.";
            case "nature_talus" -> "Осыпь подбирает материалы по крутизне и типу породы. Песок и гравий ставятся только при наличии устойчивой опоры, иначе замена пропускается.";
            case "nature_strata" -> "Пласты привязаны к мировым координатам и продолжаются между мазками. Толщина и наклон управляют рисунком, но не изменяют геометрию.";
            case "nature_transition" -> "При увеличении плавности граница камень–земля становится шире; естественность зависит и от размера пятен, и от совместимости материалов.";
            case "nature_weather" -> "Выветривание создаёт различия в породе без выдалбливания поверхности; сочетай большие пятна с умеренной детализацией.";
            default -> "Инструменты используют общую маску исходных блоков; выходные материалы определяются самим инструментом. Замены применяются только при мазке; для падающих блоков требуется твёрдая опора.";
        };
        return general + "\n\nДля инструмента «" + toolName + "»: " + context
                + "\n\nПеред применением проверь подсветку и диапазон масок. Shift раскрывает это пояснение.";
    }

    static String sliderHint(int index, String tool) {
        return switch (index) {
            case 0 -> "Глубина видимости вдоль камеры; по краям широкого FOV луч длиннее. Не загружает чанки";
            case 1 -> "Радиус объёмной кисти по двум осям; глубина фигуры равна её диаметру";
            case 2 -> switch(tool) {
                case "harmony", "temperature", "tone" -> "Процент сдвига исходного цвета к целевому";
                case "rgb_contrast", "rgb_brighten", "rgb_darken" -> "Процент коррекции RGB";
                case "blend_scatter" -> "Плотность рассеивания блоков по обе стороны границы";
                default -> "Процент смешивания результата фильтра с исходным RGB";
            };
            case 3 -> tool.equals("blend_scatter")
                    ? "Ширина рассеивания: ядро 3×3, 5×5 или 7×7"
                    : "Круглая окрестность: 5, 13 или 29 позиций";
            case 5 -> "Перепад высоты в блоках 0–8, на котором фильтр берёт соседей. Ноль не пересекает ступеньки";
            case 7 -> "Крутизна в градусах, начиная с которой предпочтителен камень";
            case 8 -> "Насколько легко нарастает мох в углублениях и влажных пятнах";
            case 9 -> "Размер крупных природных пятен в блоках, устойчив при повторной покраске";
            case 10 -> "Доля мелких вкраплений относительно крупных пятен";
            case 11 -> "Нижняя граница покраски по Y включительно, без изменения формы поверхности";
            case 12 -> "Верхняя граница покраски по Y включительно";
            case 13 -> "Зерно: другая устойчивая конфигурация пятен для каждого участка";
            case 14 -> "Плавность границы между скалой и почвой, 0–30 градусов";
            case 15 -> "Вертикальная толщина слоя горной породы, 2–24 блока";
            case 16 -> "Наклон геологических пластов относительно уровня Y";
            case 17 -> "Второй размер асимметричной кисти: для овала и прямоугольника это вторая полуось, для ромба — его высота";
            default -> "Число последовательных ступеней насыщенности, 1–4. Применяется один раз за мазок";
        };
    }

    static String sliderName(int type, String brushShape) { return switch (type) {
        case 0 -> "Дальность";
        case 1 -> switch (brushShape) {
            case "rectangle", "oval" -> "Радиус X";
            case "diamond" -> "Ширина ромба";
            default -> "Радиус кисти";
        };
        case 2 -> "Сила воздействия";
        case 3 -> "Ядро фильтра";
        case 5 -> "Допуск рельефа";
        case 7 -> "Угол скалы";
        case 8 -> "Влажность";
        case 9 -> "Размер пятен";
        case 10 -> "Детализация";
        case 11 -> "Нижняя Y";
        case 12 -> "Верхняя Y";
        case 13 -> "Зерно";
        case 14 -> "Плавность перехода";
        case 15 -> "Толщина слоя";
        case 16 -> "Наклон пластов";
        case 17 -> "diamond".equals(brushShape) ? "Высота ромба" : "Второй радиус";
        default -> "Ступеней цвета";
    }; }

    private static int[] withShapeHeight(int[] base,String brushShape) {
        if(!BrushFootprint.needsSecondRadius(brushShape))return base;
        int[] out=java.util.Arrays.copyOf(base,base.length+1);
        out[base.length]=17;
        return out;
    }
}
