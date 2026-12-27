package ru.gravityforest.terrainmorph.client;
import java.util.*;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import ru.gravityforest.terrainmorph.core.*;
import static ru.gravityforest.terrainmorph.client.ToolCatalog.*;
import static ru.gravityforest.terrainmorph.client.EditorShortcuts.*;
import ru.gravityforest.terrainmorph.client.ToolCatalog.Tool;
import static ru.gravityforest.terrainmorph.client.EditorTextRenderer.*;
/** Read-only manual view; interaction stays in the editor controller. */
final class EditorManualRenderer {
    private static final int WHITE=EditorPalette.TEXT,MUTED=EditorPalette.MUTED,ACCENT=EditorPalette.ACCENT,
            PANEL=EditorPalette.PANEL,PANEL_ALT=EditorPalette.PANEL_ALT,BOOK_GOLD=EditorPalette.BORDER;
    private static String[] correctionSettingLabels(EditorSettings settings) {
        return new String[]{
                "Палитра: "+settings.mode,
                "Цвет текстур: "+(settings.statistic==TextureColorMath.Statistic.MEDIAN?"медиана":"среднее"),
                "Пересчитать текстуры",
                "Керамика: "+(settings.showGlazed?"включена":"выключена"),
                "WASD: "+settings.cameraFlySpeed+" блоков/с",
                "Колесо: "+settings.cameraStep,
                "Модель: "+settings.rampSpace.toUpperCase(Locale.ROOT),
                "Ступеней: "+settings.rampSteps,
                "Фактура: "+settings.textureBias+"%",
                "Автопереход: края",
                "Умный порядок ΔOK",
                "Равные доли: 100%",
                "↶ Палитра (отмена)",
                "Палитра ↷ (повтор)",
                "Взять блок (B)"
        };
    }
    static void draw(DrawContext context,TextRenderer textRenderer,int width,int height,EditorSettings settings,int manualPage,int manualCategoryIndex,int manualToolIndex,String rebindAction,String rebindMessage) {
        int mw=Math.min(540,width-32),mh=Math.min(360,height-28);
        int mx=(width-mw)/2,my=(height-mh)/2;
        context.fill(mx-2,my-2,mx+mw+2,my+mh+2,EditorPalette.BORDER);
        context.fill(mx,my,mx+mw,my+mh,EditorPalette.PANEL);
        drawReadableText(context, textRenderer,Text.literal("TerraIDE   /   Настройки и справка"),mx+12,my+13,WHITE);
        drawReadableText(context, textRenderer,Text.literal("×"),mx+mw-22,my+13,WHITE);
        String[] tabs={"Клавиши","Природа","Палитра","Интерфейс","Защита","Инструменты","Коррекция"};
        int tabW=(mw-20)/tabs.length;
        for(int i=0;i<tabs.length;i++) {
            int x=mx+10+i*tabW,y=my+37;
            context.fill(x,y,x+tabW-3,y+22,i==manualPage?EditorPalette.ACTIVE:EditorPalette.RAISED);
            String tabLabel=tabs[i];
            int tabSpace=Math.max(10,tabW-8);
            if(textRenderer.getWidth(EditorFont.body(tabLabel))>tabSpace)
                tabLabel=textRenderer.trimToWidth(tabLabel,Math.max(1,tabSpace-textRenderer.getWidth("…")))+"…";
            context.drawText(textRenderer,EditorFont.body(tabLabel),
                    x+(tabW-textRenderer.getWidth(EditorFont.body(tabLabel)))/2,y+7,WHITE,false);
        }
        String info=switch(manualPage) {
            case 0 -> "G — закрыть редактор. I — инверсия управления. B — взять кубический блок под курсором. Alt+H — справка; Alt+N — Природа; Alt+P — пресеты; Alt+C — настройки цвета; Alt+T — режим импорта; Alt+R — новый узор природы. Alt+B — взять палитру участка; Alt+V — HSV-подбор; Alt+O — подсветка на рельефе; Alt+J — до/после; Alt+Q — равные доли; Alt+L — анализ. Ctrl+Z / Ctrl+Y — перемещение по истории мазков. Ctrl+Alt+Z / Ctrl+Alt+Y — история палитры. ПКМ по миру — рисование. ЛКМ в мире — поворот камеры. Shift — вниз, пробел — вверх. Колёсико над списком — прокрутка, над миром в полёте — движение к цели.";
            case 1 -> "Axiom используется для формы земли и гор, TerrainMorph — только для замены существующих блоков. Во вкладке ПРИРОДА каждая кисть имеет собственные параметры. Страница Кисть содержит общие дальность, радиус и силу; Характер, Фактура и Зона меняют художественные правила текущего инструмента. Лесная почва теперь отдаёт приоритет подзолу и земле, а мох кладёт небольшими пятнами во влажных местах.";
            case 2 -> "Справа две вкладки: HSV-подбор и маска по блокам. Градиент: перетаскивай иконки блоков для изменения порядка. Ctrl+клик выделяет несколько ступеней; Delete удаляет выделенные. Импорт по умолчанию добавляет новые блоки. Режимы импорта: добавить, заменить, смешать доли, добавить с сортировкой. По светлоте, Порядок ΔOK и OKLab/OKLCH помогают уменьшать визуальные скачки. Только полноценные кубические блоки. Ctrl+Alt+Z отменяет редактирование палитры независимо от мира.";
            case 4 -> "Защита: «Влиять на другие блоки» включает обычные обновления соседей. Без галочки TerraIDE записывает состояние напрямую, не проверяя опору соседних блоков. Игровые тики и физика сущностей продолжают работать.";
            case 3 -> "Над миром\nCtrl + колесо — радиус кисти. Alt + колесо — сила с шагом 5%.\nB — взять блок под курсором. ПКМ — рисовать.\n\nПредпросмотр\nAlt + O — цвет, маска или отключение. Alt + J — показать оригинал.\n\nКамера\nЛКМ — поворот. Пробел — вверх. Shift — вниз даже над панелями.";
            default -> "Всегда делай резервную копию карты. Nature Studio не создаёт воздух и не изменяет форму Axiom-рельефа. Маска ограничивает исходные блоки. У обычной кисти выбирается блок, у градиента — палитра; остальные инструменты используют автоматический подбор. Новая покраска может затронуть до 1 000 000 блоков за одно действие: проверяй сначала на маленьком участке. Большие действия могут задерживать игру, а ограниченная история — не сохранить каждое огромное изменение. Клавиша Esc закрывает эту справку.";
        };
        if(manualPage==0) {
            int rowY=my+75;
            int colWidth=(mw-36)/2;
            for(int i=0;i<SHORTCUT_ACTIONS.length;i++) {
                int col=i/6,row=i%6;
                int x=mx+13+col*(colWidth+8),y=rowY+row*27;
                context.fill(x,y-3,x+colWidth,y+21,i%2==0?EditorPalette.PANEL_ALT:EditorPalette.RAISED);
                String label=SHORTCUT_LABELS[i];
                int maxWidth=colWidth-68;
                if(textRenderer.getWidth(EditorFont.body(label))>maxWidth)
                    label=textRenderer.trimToWidth(label,Math.max(1,maxWidth-textRenderer.getWidth("…")))+"…";
                drawReadableText(context,textRenderer,label,x+6,y+4,WHITE);
                String assigned="Alt+"+(char)(int)shortcutKeys.get(SHORTCUT_ACTIONS[i]);
                if(SHORTCUT_ACTIONS[i].equals(rebindAction))assigned="[ ... ]";
                drawReadableText(context,textRenderer,assigned,x+colWidth-50,y+4,ACCENT);
            }
            String msg=rebindMessage;
            if(textRenderer.getWidth(EditorFont.body(msg))>mw-28)msg=textRenderer.trimToWidth(msg,mw-36)+"…";
            drawReadableText(context,textRenderer,msg,mx+17,my+mh-25,MUTED);
        } else if(manualPage==3) {
            int x=mx+16, y=my+72;
            context.fill(x,y,mx+mw-16,y+24,settings.hoverTips?EditorPalette.ACTIVE:EditorPalette.RAISED);
            drawReadableText(context,textRenderer,"Подсказки через 1,5 с",x+8,y+8,WHITE);
            drawReadableText(context,textRenderer,settings.hoverTips?"Вкл":"Выкл",mx+mw-54,y+8,settings.hoverTips?EditorPalette.ACCENT:MUTED);
            context.enableScissor(x,y+29,mx+mw-16,Math.max(y+30,my+mh-8));
            context.drawWrappedText(textRenderer,EditorFont.body(info),x,y+36,mw-32,WHITE,false);
            context.disableScissor();
        } else if(manualPage==2) {
            int x=mx+17,y=my+88,w=mw-34;
            drawReadableText(context,textRenderer,"Градиент — максимальное число блоков",x,my+73,WHITE);
            context.fill(x,y,x+w,y+36,EditorPalette.RAISED);
            drawFittedReadableText(context,textRenderer,"Лимит блоков: " + settings.gradientLimit + "   ▾",x+12,y+12,w-24,ACCENT,1.0f);
            context.drawWrappedText(textRenderer,EditorFont.body(
                    "Нажми на лимит для переключения: 24 → 32 → 48 → 64 → 96. " +
                    "Настройка сохраняется и применяется к импорту и добавлению блоков."),
                    x,my+137,w,MUTED,false);
            context.drawWrappedText(textRenderer,EditorFont.body(
                    "В градиенте сейчас: " + settings.gradientStops.size() + " блоков. " +
                    "Если уменьшить лимит, существующие материалы останутся, но новые не добавятся " +
                    "до освобождения места. Чем больше блоков, тем сложнее редактировать доли " +
                    "и тем больше команд потребуется для синхронизации."),
                    x,my+193,w,WHITE,false);
        } else if(manualPage==4) {
            int x=mx+17, y=my+82, w=mw-34;
            context.fill(x,y,x+w,y+30,EditorPalette.RAISED);
            context.fill(x,y,x+w,y+2,BOOK_GOLD);
            context.fill(x+10,y+9,x+23,y+22,EditorPalette.BACKDROP);
            context.fill(x + 10, y + 9, x + 23, y + 10, BOOK_GOLD);
            context.fill(x + 10, y + 21, x + 23, y + 22, BOOK_GOLD);
            context.fill(x + 10, y + 10, x + 11, y + 21, BOOK_GOLD);
            context.fill(x + 22, y + 10, x + 23, y + 21, BOOK_GOLD);
            if (settings.affectOtherBlocks) drawReadableText(context,textRenderer,"✓",x+12,y+11,ACCENT);
            drawFittedReadableText(context,textRenderer,"Влиять на другие блоки",x+32,y+11,w-42,WHITE,1.0f);
            String explanation = settings.affectOtherBlocks
                    ? "Включено: после замены Minecraft обновляет соседние блоки. Трава, цветы, факелы и другие зависимые блоки могут сломаться, если их новая опора не подходит."
                    : "Выключено: редактор сохраняет соседние блоки без проверки опоры. Трава, цветы, факелы и другие зависимые блоки не должны исчезать из-за самого мазка.";
            context.drawWrappedText(textRenderer,EditorFont.body(explanation),mx+20,my+120,mw-40,WHITE,false);
            int fastY=my+194;
            context.fill(x,fastY,x+w,fastY+30,EditorPalette.RAISED);
            context.fill(x+10,fastY+9,x+23,fastY+22,EditorPalette.BACKDROP);
            context.fill(x+10,fastY+9,x+23,fastY+10,BOOK_GOLD);
            context.fill(x+10,fastY+21,x+23,fastY+22,BOOK_GOLD);
            context.fill(x+10,fastY+10,x+11,fastY+21,BOOK_GOLD);
            context.fill(x+22,fastY+10,x+23,fastY+21,BOOK_GOLD);
            if(settings.fastChunkWrites)drawReadableText(context,textRenderer,"✓",x+12,fastY+11,ACCENT);
            drawFittedReadableText(context,textRenderer,"Быстрая запись в чанки (эксперимент)",x+32,fastY+11,w-42,WHITE,0.92f);
            context.drawWrappedText(textRenderer,EditorFont.body(
                    "По умолчанию выключена. Работает только у обычной кисти, без обновления соседей, " +
                    "для проверенных каменных и почвенных блоков. Остальное — обычная запись. " +
                    "Испытывай на копии мира; состояние фиксируется при начале мазка."),
                    mx+20,my+230,mw-40,MUTED,false);
        } else if(manualPage==6) {
            String[] controls=correctionSettingLabels(settings);
            int colWidth=(mw-36)/2;
            for(int i=0;i<controls.length;i++) {
                int col=i/8,row=i%8;
                int x=mx+13+col*(colWidth+8), y=my+73+row*29;
                context.fill(x,y,x+colWidth,y+25,i%2==0?EditorPalette.PANEL_ALT:EditorPalette.RAISED);
                context.fill(x,y,x+colWidth,y+1,BOOK_GOLD);
                drawFittedReadableText(context,textRenderer,controls[i],x+6,y+8,colWidth-12,WHITE,1.0f);
            }
            drawScaledReadableText(context,textRenderer,"Настройки цвета, палитры, скорости камеры и градиента",mx+15,my+mh-31,MUTED,0.8f);
        } else if(manualPage==5) {
            Tool[][] catalog={TONAL,COLOUR,MORPHOLOGY,SMOOTHING,NATURE};
            String[] names={"Тон","Цвет","Морфология","Сглаживание","Природа"};
            Tool[] list=catalog[manualCategoryIndex];
            context.fill(mx+13,my+68,mx+mw-13,my+92,EditorPalette.RAISED);
            drawReadableText(context,textRenderer,"◀",mx+22,my+75,ACCENT);
            drawReadableText(context,textRenderer,names[manualCategoryIndex],mx+75,my+75,WHITE);
            drawReadableText(context,textRenderer,"▶",mx+mw-30,my+75,ACCENT);
            if(manualToolIndex>=0 && manualToolIndex<list.length) {
                Tool item=list[manualToolIndex];
                drawReadableText(context,textRenderer,item.title,mx+20,my+110,ACCENT);
                context.drawWrappedText(textRenderer,EditorFont.body(item.help+"  Настройки расположены в единой панели под общими параметрами, а для природных кистей: общие настройки, характеристики, фактура и зона без переключения вкладок. Задержи курсор на инструменте для справки."),
                        mx+20,my+131,mw-40,WHITE,false);
                drawReadableText(context,textRenderer,"◀ Назад к инструментам",mx+20,my+mh-28,ACCENT);
            } else {
                for(int i=0;i<list.length;i++) {
                    int y=my+102+i*29;
                    context.fill(mx+16,y,mx+mw-16,y+26,i%2==0?EditorPalette.PANEL_ALT:EditorPalette.RAISED);
                    drawReadableText(context,textRenderer,list[i].title,mx+22,y+4,WHITE);
                    String description=list[i].help;
                    if(textRenderer.getWidth(EditorFont.body(description))>mw-200)
                        description=textRenderer.trimToWidth(description,mw-217)+"…";
                    drawReadableText(context,textRenderer,description,mx+174,y+4,MUTED);
                }
            }
        } else {
            context.drawWrappedText(textRenderer,EditorFont.body(info),mx+16,my+72,mw-32,WHITE,false);
        }
    }
    
    

}
