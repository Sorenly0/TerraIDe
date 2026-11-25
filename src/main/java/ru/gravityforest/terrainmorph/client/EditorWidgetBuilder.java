package ru.gravityforest.terrainmorph.client;

import java.io.IOException;
import ru.gravityforest.terrainmorph.client.EditorChromeRenderer.CompactLabel;
import ru.gravityforest.terrainmorph.client.EditorChromeRenderer.ToolGlyph;
import ru.gravityforest.terrainmorph.client.EditorChromeRenderer.TabGlyph;
import ru.gravityforest.terrainmorph.client.ToolCatalog.Tool;
import static ru.gravityforest.terrainmorph.client.ToolCatalog.*;
import static ru.gravityforest.terrainmorph.client.MaskBlockCatalog.blockLabel;
import static ru.gravityforest.terrainmorph.client.EditorShortcuts.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import ru.gravityforest.terrainmorph.core.MaterialFamily;
import ru.gravityforest.terrainmorph.core.ToolMaterialPolicy;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.GradientPalette;
import ru.gravityforest.terrainmorph.core.BrushFootprint;
import ru.gravityforest.terrainmorph.core.GradientWeights;
import ru.gravityforest.terrainmorph.core.GradientCategories;
import ru.gravityforest.terrainmorph.core.PaintMask;
import ru.gravityforest.terrainmorph.core.PerceptualPalette;
import ru.gravityforest.terrainmorph.core.GradientImport;
import ru.gravityforest.terrainmorph.core.NatureSettingsProfile;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.NatureEnvironment;
import ru.gravityforest.terrainmorph.core.GeologyProfile;
import ru.gravityforest.terrainmorph.core.HsvColor;
import ru.gravityforest.terrainmorph.core.MaskRules;
import ru.gravityforest.terrainmorph.core.SourceBlockMask;
import ru.gravityforest.terrainmorph.core.MaskBlockCategories;
import ru.gravityforest.terrainmorph.core.OperationTimeline;
import ru.gravityforest.terrainmorph.core.GradientHelp;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen.HelpTip;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen.RecentBlockWidget;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen.ToolListWidget;


/** Builds the tool panels and widgets for the current layout. */
final class EditorWidgetBuilder {
    private final TerrainMorphScreen host;
    EditorWidgetBuilder(TerrainMorphScreen host){this.host=host;}
    void init() {
        if (!host.gpuModeInitialized) {
            EditorWorldViewportTarget.setEnabled(host.mc(), true);
            host.gpuModeInitialized = true;
        }
        EditorFreeCamera.activate(host.mc());
        host.cameraController.resetFrame();
        host.validateSavedGradient();
        host.settingsScroll=Math.clamp(host.settingsScroll,0,host.maxSettingsScroll());

        host.search = null;
        host.rightSearch=null;
        host.presetName=null;
        host.helpTips.clear();
        host.recentBlockWidgets.clear();
        host.gradientModalButtons.clear();
        host.compactLabels.clear();
        host.toolGlyphs.clear();
        host.tabGlyphs.clear();
        addAllToolButtons();
        {
            int shapeX=host.toolX()+4,shapeY=host.brushShapeButtonY();
            int shapeW=host.toolW()-10;
            ButtonWidget shapeButton=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->
                    host.openOptionMenu("brush_shape",shapeX,shapeY,shapeW)).dimensions(shapeX,shapeY,shapeW,18).build());
            host.compactLabels.add(new CompactLabel(shapeButton,"Форма: "+host.brushShapeLabel()+" ▾",false));
            host.helpTips.add(new host.HelpTip(shapeX,shapeY,shapeW,18,
                    "Форма мазка и подсветки: круг, овал, квадрат, прямоугольник, ромб. Второй радиус есть у овала и прямоугольника."));
        }
        if (TerrainMorphScreen.biomeMode()) biomeWidgets();
        boolean natureSelection=TerrainMorphScreen.SETTINGS.category.equals("Природа") && !TerrainMorphScreen.biomeMode();
        boolean environmentRelevant=NatureToolOptions.environmentRelevant(TerrainMorphScreen.SETTINGS.tool);
        // Only the single-block brush needs a material picker. The gradient
        // has its own palette; tonal, color, morphology, smoothing and nature
        // tools calculate replacement blocks from their own algorithms.
        if (natureSelection && environmentRelevant) {
            int x=host.toolX()+4, y=EditorToolLayout.NATURE_MATERIAL_ROW_Y, w=host.toolW()-10;
            ButtonWidget environmentButton=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->{
                host.natureEnvironmentOpen=true;host.refreshLayout();
            }).dimensions(x,y,w,19).build());
            host.compactLabels.add(new CompactLabel(environmentButton,"Материалы: "+NatureEnvironment.label(TerrainMorphScreen.SETTINGS.natureEnvironment)+" ▾",false));
            host.helpTips.add(new host.HelpTip(x,y,w,19,
                    "Какие блоки использовать. Авто — подбирать по биому мира; вручную — выбрать лес, тайгу, пустыню и другие наборы. Не меняет биом мира и рисунок покрытия."));
        } else if (natureSelection && NatureToolOptions.geologyRelevant(TerrainMorphScreen.SETTINGS.tool)) {
            int x=host.toolX()+4, y=EditorToolLayout.NATURE_MATERIAL_ROW_Y, w=host.toolW()-10;
            ButtonWidget geologyButton=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->
                    host.openOptionMenu("nature_geology",x,y,w)).dimensions(x,y,w,19).build());
            host.compactLabels.add(new CompactLabel(geologyButton,"Порода: "+GeologyProfile.label(TerrainMorphScreen.SETTINGS.natureGeology)+" ▾",false));
            host.helpTips.add(new host.HelpTip(x,y,w,19,
                    "Какие породы использовать: выбирает подходящие виды камня для скал и других природных инструментов. Не меняет рисунок покрытия."));
        } else if (ToolMaterialPolicy.hasExplicitBlockPicker(TerrainMorphScreen.SETTINGS.tool)) {
            int x=host.toolX()+4, y=41, w=host.toolW()-10;
            ButtonWidget currentBlock=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->host.openMaskDialog("paint"))
                    .dimensions(x,y,w,18).build());
            host.compactLabels.add(new CompactLabel(currentBlock,"    "+blockLabel(TerrainMorphScreen.SETTINGS.paintBlock),false));
            host.helpTips.add(new host.HelpTip(x,y,w,18,"Выбрать блок для обычной кисти."));
            // The recent blocks picker is meaningful only for the ordinary brush.
            int recentX=host.recentRowX();
            int cellWidth=host.recentCellWidth();
            List<String> recentItems=new ArrayList<>(TerrainMorphScreen.RECENT_BLOCKS);
            TerrainMorphScreen.recentPage=Math.clamp(TerrainMorphScreen.recentPage,0,host.maxRecentOffset());
            for (int i=0;i<host.recentVisibleCount();i++) {
                int at=TerrainMorphScreen.recentPage+i;
                if(at>=recentItems.size())break;
                String recentId=recentItems.get(at);
                int recentButtonX=recentX+i*(cellWidth+host.recentGap());
                ButtonWidget recentButton=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->{
                    TerrainMorphScreen.SETTINGS.paintBlock=recentId;TerrainMorphScreen.rememberPaintBlock(recentId);
                    TerrainMorphScreen.SETTINGS.send("terrainfx paint-block "+recentId);TerrainMorphScreen.savePreferences();host.refresh();
                }).dimensions(recentButtonX,host.recentRowY(),cellWidth,16).build());
                host.recentBlockWidgets.add(new host.RecentBlockWidget(recentButton,recentId));
                host.helpTips.add(new host.HelpTip(recentButtonX,host.recentRowY(),cellWidth,16,
                        "Недавний блок: "+blockLabel(recentId)+" · "+recentId));
            }
            if(host.maxRecentOffset()>0)host.helpTips.add(new host.HelpTip(host.recentTrackX(),host.recentTrackY()-2,host.recentTrackW(),8,
                    "Прокрути ползунок, чтобы посмотреть больше недавних блоков."));
        }
        if (natureSelection) {
            int x = host.toolX()+4, y = EditorToolLayout.NATURE_LOOK_ROW_Y, w = host.toolW()-10;
            String look = NatureSettingsProfile.currentLookLabel(TerrainMorphScreen.SETTINGS.currentNatureProfile());
            ButtonWidget lookButton = host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->
                    host.openOptionMenu("nature_preset",x,y,w)).dimensions(x,y,w,18).build());
            host.compactLabels.add(new CompactLabel(lookButton,"Рисунок: "+look+" ▾",false));
            host.helpTips.add(new host.HelpTip(x,y,w,18,
                    "Как распределить материалы: влажность, размер пятен, детализация и плавность переходов. " +
                    "Не переключает материал, среду, породу, маски или инструмент. " +
                    "После ручной настройки ползунков показывается «Свой»."));
        }
        int bx = host.toolX();
        int w = host.toolW() - 4;
        int actions = host.actionsY();
        // Gradient palette editor is integrated into the scrolling left tool settings.
        
        
        
        if (TerrainMorphScreen.SETTINGS.category.equals("Цвет") && TerrainMorphScreen.SETTINGS.tool.equals("harmony")) {
            host.btn("Гармония: " + host.harmonyName(),
                    "Список цветовых схем в виде столбика: аналоговая, комплементарная, триада и другие.",
                    bx, actions + 21, w, 18, () -> host.openOptionMenu("harmony",bx,actions + 21,w));
        }
        if (TerrainMorphScreen.SETTINGS.category.equals("Цвет") && TerrainMorphScreen.SETTINGS.tool.equals("saturation")) {
            host.btn("Направление: " + (TerrainMorphScreen.SETTINGS.saturationMode.equals("more") ? "+ насыщеннее" : "− менее насыщенно"),
                    "Открыть список направления насыщенности в виде столбика.",
                    bx,actions+21,w,18,()->host.openOptionMenu("saturation_mode",bx,actions+21,w));
        }
        if (TerrainMorphScreen.SETTINGS.category.equals("Цвет") && TerrainMorphScreen.SETTINGS.tool.equals("temperature")) {
            host.btn("Температура: " + (TerrainMorphScreen.SETTINGS.temperature.equals("warm") ? "теплее" : "холоднее"),
                    "Открыть список направления температуры.",
                    bx, actions + 21, w, 18, () -> host.openOptionMenu("temperature_mode",bx,actions + 21,w));
            host.btn("Светлота: "+(TerrainMorphScreen.SETTINGS.temperatureKeepLight?"сохранить":"разрешить сдвиг"),
                    "Открыть список режима светлоты.",
                    bx,actions+42,w,18,()->host.openOptionMenu("temperature_light",bx,actions+42,w));
        }
        if (TerrainMorphScreen.SETTINGS.category.equals("Природа") && !TerrainMorphScreen.biomeMode()) {
            if(TerrainMorphScreen.SETTINGS.tool.equals("nature_grass")) {
                host.btn("Покров: " + (TerrainMorphScreen.SETTINGS.natureGrassMode.equals("mostly")?"густой":"обычный"),
                        "Переключить естественный и преимущественно травяной покров. На отвесных скалах траву не создаёт.",
                        bx,actions+6,w,18,()->{
                            TerrainMorphScreen.SETTINGS.natureGrassMode=TerrainMorphScreen.SETTINGS.natureGrassMode.equals("mostly")?"natural":"mostly";
                            TerrainMorphScreen.SETTINGS.send("terrainfx nature grass-mode "+TerrainMorphScreen.SETTINGS.natureGrassMode);host.refresh();});
            }
        }
        if(host.isNeighborTool() && !TerrainMorphScreen.SETTINGS.tool.equals("blend_scatter")) {
            host.btn("Ядро: "+(TerrainMorphScreen.SETTINGS.squareKernel?"квадрат":"круг"),
                    "Открыть список формы ядра: круг или квадрат.",
                    bx,actions+21,w,18,()->host.openOptionMenu("kernel_shape",bx,actions+21,w));
        }
        if(!TerrainMorphScreen.biomeMode()) {
            boolean internalRelevant=ToolSliderCatalog.usesNeighbourSamples(TerrainMorphScreen.SETTINGS.tool);
            int foundationOffset=TerrainMorphScreen.SETTINGS.category.equals("Природа")?(TerrainMorphScreen.SETTINGS.tool.equals("nature_grass")?30:6):
                    TerrainMorphScreen.SETTINGS.tool.equals("temperature")?66:
                    TerrainMorphScreen.SETTINGS.tool.equals("gradient_brush")?1:
                    host.isNeighborTool() || TerrainMorphScreen.SETTINGS.tool.equals("saturation") || TerrainMorphScreen.SETTINGS.tool.equals("harmony")?46:16;
            int internalY=actions+foundationOffset;
            if(internalRelevant && internalY>=host.toolSectionTop() && internalY+17<=host.toolSectionBottom()) {
                boolean enabled=TerrainMorphScreen.SETTINGS.internalInfluenceTools.contains(TerrainMorphScreen.SETTINGS.tool);
                host.btn((enabled?"☑ ":"☐ ")+"Внутр. блоки влияют",
                    "Выключено: фильтр получает цвета только открытых поверхностных блоков. " +
                    "Включено: погребённые под поверхностью блоки могут участвовать в вычислении цвета/морфологии, " +
                    "но сами не перекрашиваются. Для кистей без фильтра соседей эффект может быть незаметен. " +
                    "Настройка отдельная для каждого инструмента.",
                    bx,internalY,w,16,()->{
                        if(!TerrainMorphScreen.SETTINGS.internalInfluenceTools.add(TerrainMorphScreen.SETTINGS.tool))TerrainMorphScreen.SETTINGS.internalInfluenceTools.remove(TerrainMorphScreen.SETTINGS.tool);
                        TerrainMorphScreen.SETTINGS.syncInternalInfluence();
                        TerrainMorphScreen.savePreferences();host.refresh();
                    });
            }
            int foundationY=internalY+(internalRelevant?17:0);
            if(foundationY>=host.toolSectionTop() && foundationY+17<=host.toolSectionBottom()) {
                boolean enabled=TerrainMorphScreen.SETTINGS.fallingFoundationTools.contains(TerrainMorphScreen.SETTINGS.tool);
                host.btn((enabled?"☑ ":"☐ ")+"Опора для сыпучих",
                    "Выключено: песок, гравий и другие падающие блоки без опоры не ставятся. Включено: при необходимости в воздухе под всем столбом песка или гравия создаётся одна прочная опора. Это меняет форму рельефа; оба блока попадают в одну отмену Ctrl+Z. Настройка отдельная для каждой кисти.",
                    bx,foundationY,w,16,()->{
                        if(!TerrainMorphScreen.SETTINGS.fallingFoundationTools.add(TerrainMorphScreen.SETTINGS.tool))TerrainMorphScreen.SETTINGS.fallingFoundationTools.remove(TerrainMorphScreen.SETTINGS.tool);
                        TerrainMorphScreen.SETTINGS.send("terrainfx falling-foundation "+(TerrainMorphScreen.SETTINGS.fallingFoundationTools.contains(TerrainMorphScreen.SETTINGS.tool)?"on":"off"));
                        TerrainMorphScreen.savePreferences();host.refresh();
                    });
            }
        }
        for(int i=0;i<host.activeSliders().length;i++) {
            int parameter=host.activeSliders()[i],y=host.sliderY(i);
            if(y>=host.parameterTop() && y+TerrainMorphScreen.SLIDER_ROW<host.historyTop()-5
                    && (i<host.commonSliderCount() || y>=host.toolSectionTop() && y+TerrainMorphScreen.SLIDER_ROW<=host.toolSectionBottom()))
                host.helpTips.add(new host.HelpTip(host.sliderLeft(),y,host.sliderWidth(),TerrainMorphScreen.SLIDER_ROW,host.detailedSliderHelp(parameter)));
        }
        
        ButtonWidget settingsGear=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->{host.manualOpen=true;host.manualPage=0;host.refreshLayout();})
                .dimensions(host.toolX()+host.toolW()-24,7,19,19).build());
        host.toolGlyphs.add(new ToolGlyph(settingsGear,"settings_gear",Identifier.of("terrainmorph","textures/gui/tools/settings_gear.png")));
        host.helpTips.add(new host.HelpTip(host.toolX()+host.toolW()-24,7,19,19,"Настройки TerraIDE: клавиши, справка и новая вкладка «Коррекция цвета»."));
        int clearX=host.toolX()+host.toolW()-27, clearY=host.historyTop()+8;
        ButtonWidget clearOps=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->{
            TerrainMorphClient.finishBeforeHistory();TerrainMorphScreen.SETTINGS.send("terrainfx clear-history");
        }).dimensions(clearX,clearY,20,18).build());
        host.compactLabels.add(new CompactLabel(clearOps,"×",false));
        host.helpTips.add(new host.HelpTip(clearX,clearY,20,18,"Очистить всю историю редактирования (Ctrl+Z/Y после этого будут недоступны). Мир не меняется."));
        if(host.gradientTool()) {
            int toggleX=host.toolX()+host.toolW()-46;
            ButtonWidget historyToggle=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->{
                host.gradientHistoryExpanded=!host.gradientHistoryExpanded;
                host.gradientListScroll=0;
                host.refreshLayout();
            }).dimensions(toggleX,host.historyTop()+8,17,18).build());
            host.compactLabels.add(new CompactLabel(historyToggle,host.gradientHistoryExpanded?"▴":"▾",false));
            host.helpTips.add(new host.HelpTip(toggleX,host.historyTop()+8,17,18,
                    host.gradientHistoryExpanded?"Свернуть историю и увеличить список градиента":"Показать полную историю"));
        }
        rightWidgets();
        inlineGradientWidgets();
        // The old full-screen gradient popup is retired; its controls live on the left.
        lockBackgroundWidgets();
    }

    void addAllToolButtons() {
        host.visibleToolList.clear();
        int y=36-host.toolListScroll;
        for(int group=0;group<TerrainMorphScreen.ALL_TOOL_GROUPS.length;group++) {
            y+=TerrainMorphScreen.TOOL_GROUP_HEADER;
            String label=CATEGORIES[group];
            Tool[] items=TerrainMorphScreen.ALL_TOOL_GROUPS[group];
            for(int index=0;index<items.length;index++) {
                Tool item=items[index];
                int iconGroupWidth=TerrainMorphScreen.TOOL_ICON_SIZE+(TerrainMorphScreen.TOOL_ICON_COLUMNS-1)*TerrainMorphScreen.TOOL_ICON_STEP;
                int px=host.listX()+Math.max(3,(host.listW()-iconGroupWidth)/2)
                        +(index%TerrainMorphScreen.TOOL_ICON_COLUMNS)*TerrainMorphScreen.TOOL_ICON_STEP;
                int py=y+(index/TerrainMorphScreen.TOOL_ICON_COLUMNS)*TerrainMorphScreen.TOOL_ICON_STEP;
                if(py>=32 && py+TerrainMorphScreen.TOOL_ICON_SIZE<=host.height-10) {
                    ButtonWidget widget=host.addEditorWidget(ButtonWidget.builder(Text.empty(), b -> host.selectFromList(label,item))
                            .dimensions(px,py,TerrainMorphScreen.TOOL_ICON_SIZE,TerrainMorphScreen.TOOL_ICON_SIZE).build());
                    host.visibleToolList.add(new host.ToolListWidget(widget,item));
                    Identifier icon=TerrainMorphScreen.TOOL_ICONS.get(item.id);
                    if(icon!=null)host.toolGlyphs.add(new ToolGlyph(widget,item.id,icon));
                    host.helpTips.add(new host.HelpTip(px,py,TerrainMorphScreen.TOOL_ICON_SIZE,TerrainMorphScreen.TOOL_ICON_SIZE,
                            ToolHelp.expandedHelp(item.title,item.help)));
                }
            }
            y+=((items.length+TerrainMorphScreen.TOOL_ICON_COLUMNS-1)/TerrainMorphScreen.TOOL_ICON_COLUMNS)*TerrainMorphScreen.TOOL_ICON_STEP+7;
        }
        
    }

    void addMaskRailButton(String side,int x,int y,Identifier texture,String title,String description) {
        ButtonWidget widget=host.addEditorWidget(ButtonWidget.builder(Text.empty(), b -> host.openMaskDialog(side))
                .dimensions(x,y,TerrainMorphScreen.TOOL_ICON_SIZE,TerrainMorphScreen.TOOL_ICON_SIZE).build());
        host.toolGlyphs.add(new ToolGlyph(widget,"mask_"+side,texture));
        host.helpTips.add(new host.HelpTip(x,y,TerrainMorphScreen.TOOL_ICON_SIZE,TerrainMorphScreen.TOOL_ICON_SIZE,ToolHelp.expandedHelp(title,description)));
    }

    void rightWidgets() {
        int x=host.rx(),w=host.pw();
        if(!TerrainMorphScreen.SETTINGS.rightPanel.equals("help")&&!TerrainMorphScreen.SETTINGS.rightPanel.equals("masks"))TerrainMorphScreen.SETTINGS.rightPanel="help";
        String[] modes={"help", "masks"};
        String[] iconNames={"harmony", "mask_source"};
        String[] labels={"HSV · подбор", "Маска по блокам"};
        int tabSize=21, tabSpacing=4;
        int tabsStart=x+(w-modes.length*tabSize-(modes.length-1)*tabSpacing)/2;
        for(int i=0;i<modes.length;i++){
            String target=modes[i];int posX=tabsStart+i*(tabSize+tabSpacing);
            ButtonWidget widget=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->{TerrainMorphScreen.SETTINGS.rightPanel=target;host.refresh();})
                    .dimensions(posX,8,tabSize,tabSize).build());
            host.helpTips.add(new host.HelpTip(posX,8,tabSize,tabSize,labels[i]));
            host.tabGlyphs.add(new TabGlyph(widget,Identifier.of("terrainmorph","textures/gui/tools/"+iconNames[i]+".png"),target));
        }
        if(TerrainMorphScreen.SETTINGS.rightPanel.equals("masks")){maskRightWidgets();return;}
        if(TerrainMorphScreen.SETTINGS.rightPanel.equals("help")){helpWidgets();return;}

        if(TerrainMorphScreen.SETTINGS.rightPanel.equals("settings")){settingsWidgets();return;}
        
    }

    void inlineGradientWidgets() {
        if(!host.gradientTool())return;
        host.clampGradientListScroll();
        // Use exactly the same bounds for widgets, hit-testing and rendering.
        int x=host.gradientInnerX(),w=host.gradientInnerWidth();
        int head=host.gradientPanelY();
        // The full-palette clear action remains visible with expanded palettes.
        int clearX=x+w-19;
        host.btn("×","Очистить все блоки градиента (можно отменить Ctrl+Alt+Z)",
                clearX,head,18,18,()->{host.clearGradient();host.gradientListScroll=0;});
        String gradientSwitchLabel=host.gradientAdvancedOpen?"‹ Список":"Параметры ▾";
        int buttonY=head+19;
        int half=EditorTextFit.firstButtonWidth(w,4,"+ Блок",gradientSwitchLabel,
                label->host.font().getWidth(EditorFont.body(label)));
        host.btn("+ Блок","Выбрать блок для градиента",x,buttonY,half,16,
                ()->host.openMaskDialog("gradient"));
        host.btn(gradientSwitchLabel,
                "Переключить список материалов и параметры градиента",
                x+half+4,buttonY,w-half-4,16,()->{
                    host.gradientAdvancedOpen=!host.gradientAdvancedOpen;
                    host.gradientListScroll=0;host.refreshLayout();
                });
        int visible=host.gradientVisibleRows();
        for(int row=0;row<visible;row++){
            final int index=host.gradientListScroll+row;
            if(index>=host.gradientEntryCount())break;
            int y=host.gradientListRowY(index);
            if(y<host.gradientRowsY() || y+TerrainMorphScreen.GRADIENT_INLINE_ROW>host.gradientRowsBottom())break;
            if(host.gradientAdvancedOpen){
                switch(index){
                    case 0 -> host.btn("Мазок: "+(TerrainMorphScreen.SETTINGS.gradientContinue?"вдоль пути":"от центра"),
                            "Вдоль пути: весь градиент распределён по длине мазка. От центра: внутри каждого отпечатка.",
                            x,y,w,17,()->{
                                TerrainMorphScreen.SETTINGS.gradientContinue=!TerrainMorphScreen.SETTINGS.gradientContinue;
                                TerrainMorphScreen.SETTINGS.send("terrainfx gradient mode "+(TerrainMorphScreen.SETTINGS.gradientContinue?"continue":"overwrite"));
                                TerrainMorphScreen.savePreferences();host.refreshLayout();
                            });
                    case 1 -> host.btn("Кривая: "+TerrainMorphScreen.bezierLabel()+" ▾",
                            "Профиль продвижения по ступеням",x,y,w,17,
                            ()->host.openOptionMenu("gradient_curve",x,y,w));
                    case 2 -> host.btn("Плавность: "+TerrainMorphScreen.SETTINGS.gradientSoftness+"%",
                            "Ширина перехода между соседними материалами",x,y,w,17,()->{
                                TerrainMorphScreen.SETTINGS.gradientSoftness=(TerrainMorphScreen.SETTINGS.gradientSoftness+25)%125;
                                TerrainMorphScreen.SETTINGS.send("terrainfx gradient softness "+TerrainMorphScreen.SETTINGS.gradientSoftness);
                                TerrainMorphScreen.savePreferences();host.refreshLayout();
                            });
                    case 3 -> host.btn("Равные доли","Сделать доли одинаковыми",x,y,w,17,host::equalPaletteWeights);
                    case 4 -> host.btn("Сортировать по цвету","Выровнять порядок близких цветов",x,y,w,17,host::smartSortPalette);
                    case 5 -> host.btn("Обратить порядок","Поменять начало и конец",x,y,w,17,host::reverseGradient);
                    case 6 -> host.btn("Отменить палитру","Отменить последнее изменение списка",x,y,w,17,host::undoPalette);
                    case 7 -> host.btn("Вернуть палитру","Повторить отменённое изменение",x,y,w,17,host::redoPalette);
                    case 8 -> host.btn("Импорт: "+host.importModeTitle(),
                            "Заменить палитру, добавить или смешать при импорте HSV",x,y,w,17,()->{
                                host.cycleImportMode();TerrainMorphScreen.savePreferences();host.refreshLayout();
                            });
                    case 9 -> host.btn("Новый переход","Начать новую область градиента без очистки блоков",x,y,w,17,
                            ()->TerrainMorphScreen.SETTINGS.send("terrainfx gradient new"));
                    default -> { }
                }
                continue;
            }
            int controlWidth=GradientPanelLayout.CONTROL_WIDTH;
            int controlsX=GradientPanelLayout.controlsX(x,w);
            int rowButtonY=y+GradientPanelLayout.CONTROL_OFFSET_Y;
            host.btn("↑","Переместить "+blockLabel(TerrainMorphScreen.SETTINGS.gradientStops.get(index))+" выше",
                    controlsX,rowButtonY,controlWidth,GradientPanelLayout.CONTROL_HEIGHT,()->host.moveGradientStop(index,-1));
            host.btn("↓","Переместить "+blockLabel(TerrainMorphScreen.SETTINGS.gradientStops.get(index))+" ниже",
                    controlsX+controlWidth+1,rowButtonY,controlWidth,GradientPanelLayout.CONTROL_HEIGHT,()->host.moveGradientStop(index,1));
            host.btn("×","Удалить только "+blockLabel(TerrainMorphScreen.SETTINGS.gradientStops.get(index)),
                    controlsX+2*(controlWidth+1),rowButtonY,controlWidth,GradientPanelLayout.CONTROL_HEIGHT,
                    ()->{host.removeGradientStop(index);host.clampGradientListScroll();});
            host.helpTips.add(new host.HelpTip(x+1,y,Math.max(12,controlsX-x-2),TerrainMorphScreen.GRADIENT_INLINE_ROW,
                    blockLabel(TerrainMorphScreen.SETTINGS.gradientStops.get(index))+" — "+TerrainMorphScreen.SETTINGS.gradientWeights.get(index)+"%. " +
                    "Нажми полосу доли или перетащи её для изменения процента."));
        }
    }

    void gradientPopupWidgets() {
        if(!host.gradientEditorOpen)return;
        int x=host.gradientPopupX(),w=host.gradientPopupWidth();
        host.btn("×", "Закрыть редактор градиента",x+w-27,11,21,18,()->{host.gradientEditorOpen=false;host.optionMenuKind=null;host.refreshLayout();});
        
        host.btn("+ Выбрать блок", "Открыть поиск всех пригодных блоков, добавить выбранный в градиент.",
                x+6,35,w-12,18,()->host.openMaskDialog("gradient"));
        host.presetNames=PresetLibrary.names();
        host.presetName=new TextFieldWidget(host.font(),x+6,57,w-57,17,Text.literal("Имя пресета"));
        host.presetName.setMaxLength(64);host.addEditorWidget(host.presetName);
        host.btn("Сохр.","Сохранить полный пресет с текущими настройками.",x+w-49,57,43,17,()->{
            try {String name=host.presetName.getText();TerrainMorphScreen.savePreferences();PresetLibrary.save(name,TerrainMorphScreen.SETTINGS.prefPath());host.presetMessage="Сохранено: "+name;host.refresh();}
            catch(Exception ex){host.presetMessage="Ошибка: "+ex.getMessage();}
        });
        String preset=host.presetNames.isEmpty()?"Нет пресета":host.presetNames.get(Math.floorMod(host.selectedPreset,host.presetNames.size()));
        host.btn("◀", "Предыдущий пресет", x+6,78,22,17,()->{host.selectedPreset=Math.max(0,host.selectedPreset-1);host.refresh();});
        host.btn(preset,"Загрузить пресет: "+preset,x+31,78,w-85,17,()->{
            if(host.presetNames.isEmpty())return;
            try {PresetLibrary.load(preset,TerrainMorphScreen.SETTINGS.prefPath());TerrainMorphScreen.loadPreferences();TerrainMorphScreen.sync(MinecraftClient.getInstance());host.presetMessage="Загружено: "+preset;host.refresh();}
            catch(Exception ex){host.presetMessage="Ошибка: "+ex.getMessage();}
        });
        host.btn("▶","Следующий пресет",x+w-51,78,21,17,()->{host.selectedPreset=Math.min(host.presetNames.size()-1,host.selectedPreset+1);host.refresh();});
        host.btn("×","Удалить пресет: "+preset,x+w-27,78,21,17,()->{
            if(host.presetNames.isEmpty())return;
            try{PresetLibrary.delete(preset);host.selectedPreset=0;host.refresh();}catch(Exception ex){host.presetMessage="Ошибка: "+ex.getMessage();}
        });
        
        host.gradientTop=99;
        host.stopScroll=Math.clamp(host.stopScroll,0,host.maxStopScroll());
        host.stopTrackY=host.stopListY();
        host.stopTrackH=host.visibleStopRows()*TerrainMorphScreen.STOP_ROW-2;
        List<Integer> indices=host.visibleStops();
        for(int j=0;j<host.visibleStopRows();j++) {
            int visible=host.stopScroll+j;
            if(visible>=indices.size())break;
            int index=indices.get(visible);
            String id=TerrainMorphScreen.SETTINGS.gradientStops.get(index);
            int sy=host.stopListY()+j*TerrainMorphScreen.STOP_ROW;
            host.helpTips.add(new host.HelpTip(x+6,sy,19,18,"Перетащи иконку вверх/вниз. Ctrl+клик — выбрать несколько, Delete — удалить."));
            boolean inactive=!host.gradientEnabled(id);
            host.coloredButton((host.activeStop==index?"▶ ":"")+blockLabel(id),
                    "Активная ступень: "+id+". Клик для выбора ступени, затем можно заменить её через каталог.",
                    x+25,sy,w-92,19,inactive,()->{host.activeStop=host.activeStop==index?-1:index;host.refresh();});
            host.btn("↑","Выше",x+w-65,sy,17,18,()->host.moveGradientStop(index,-1));
            host.btn("↓","Ниже",x+w-46,sy,17,18,()->host.moveGradientStop(index,1));
            host.btn("×","Удалить блок",x+w-27,sy,17,18,()->host.removeGradientStop(index));
        }
        int y=host.stopListY()+host.visibleStopRows()*TerrainMorphScreen.STOP_ROW+4;
        int half=(w-15)/2;
        host.btn("По светлоте", "Сортировка по светлоте OKLab",x+6,y,half,17,host::sortGradient);
        host.btn("Обратить", "Поменять порядок ступеней",x+9+half,y,w-15-half,17,host::reverseGradient);
        host.btn(TerrainMorphScreen.SETTINGS.gradientContinue?"✓ Продолжение":"□ Продолжение",
                "Открыть список режима мазка: продолжение или перекрытие.",
                x+6,y+21,w-12,17,()->host.openOptionMenu("gradient_mode",x+6,y+21,w-12));
        host.btn("Кривая: "+TerrainMorphScreen.bezierLabel(),"Открыть список профилей перехода между цветовыми ступенями.",x+6,y+42,w-12,17,()->
                host.openOptionMenu("gradient_curve",x+6,y+42,w-12));
        host.btn("Новая обл.","Создать новый рисунок градиента, не удаляя блоки",x+6,y+63,half,17,()->TerrainMorphScreen.SETTINGS.send("terrainfx gradient new"));
        host.btn("Очистить", "Очистить палитру",x+9+half,y+63,w-15-half,17,host::clearGradient);
        
        host.helpTips.add(new host.HelpTip(x+7,host.gradientPreviewY(),w-14,19,
                "Сверху доли реальных блоков. Снизу — идеальный непрерывный цветовой переход для сравнения."));
     }

    void previewWidgets() {
        int x=host.rx(),w=host.pw();
        host.btn("Поверхность: "+switch(TerrainMorphScreen.SETTINGS.previewTerrain) {
                case "cliff" -> "скала";
                case "shore" -> "берег";
                default -> "лесная земля";
            },"Моделирование распределения цветов на 2D-макете. Не изменяет мир и не показывает реальные грани текстуры.",
                x+7,53,w-14,21,()->{TerrainMorphScreen.SETTINGS.previewTerrain=switch(TerrainMorphScreen.SETTINGS.previewTerrain){
                    case "ground"->"cliff";case "cliff"->"shore";default->"ground";};host.refresh();});
        host.btn("Размер пятен: "+TerrainMorphScreen.SETTINGS.previewPatchSize+" б.",
                "Размер больших цветовых пятен; предпросмотр использует реальные цвета материалов, но не меняет параметры кисти.",
                x+7,80,w-14,21,()->{TerrainMorphScreen.SETTINGS.previewPatchSize=TerrainMorphScreen.SETTINGS.previewPatchSize>=32?4:TerrainMorphScreen.SETTINGS.previewPatchSize+4;host.refresh();});
        host.btn("Взять палитру участка (Alt+B)",
                "Считывает блоки и их доли из квадрата 7×7 около последней точки прицеливания. Только существующие полноценные кубы; мир не меняется.",
                x+7,275,w-14,23,host::sampleNearbyPalette);
        int half=(w-22)/2;
        host.btn("Равные доли", "Распределить глобальные 100% поровну между ступенями.",
                x+7,307,half,21,host::equalPaletteWeights);
        host.btn("Порядок ΔOK", "Сортировка по восприятию цвета; крайние ступени сохраняются.",
                x+12+half,307,half,21,host::smartSortPalette);
        host.btn("Управление цветом", "Открыть настройки коррекции цветов через шестерёнку редактора.",
                x+7,342,w-14,21,()->{host.manualOpen=true;host.manualPage=6;host.refreshLayout();});
        if(host.height>475) {
            host.btn("На рельефе: " + switch(TerrainMorphScreen.SETTINGS.worldPreviewMode) {
                    case "colors" -> "цвета";
                    case "coverage" -> "маска";
                    default -> "выкл";
                },"3D-подсветка видимых граней: приближённые ожидаемые цвета или покрытие."
                        + " Не изменяет блоки и ограничена 256 гранями на кисть. Alt+O.",
                    x+7,370,w-14,22,host::cycleWorldPreview);
            host.btn("Сравнение: " + (TerrainMorphScreen.SETTINGS.compareBefore?"ДО (оригинал)":"ПОСЛЕ (предпросмотр)"),
                    "Показать оригинальную поверхность без цветовой подсветки или вернуть цветовую подсветку."
                        + " Alt+J. Мир не меняется.",
                    x+7,398,w-14,22,host::toggleWorldComparison);
        }
    }

    void settingsWidgets() {
        int x=host.rx(),w=host.pw();
        host.btn("Палитра: "+TerrainMorphScreen.SETTINGS.mode,"Выбор безопасных/натуральных/пользовательских блоков."
                ,x+6,52,w-12,18,()->{TerrainMorphScreen.SETTINGS.mode=switch(TerrainMorphScreen.SETTINGS.mode){case "safe"->"natural";case "natural"->"custom";default->"safe";};TerrainMorphScreen.SETTINGS.send("terrainfx palette mode "+TerrainMorphScreen.SETTINGS.mode);host.refresh();});
        host.btn("Цвет текстур: "+(TerrainMorphScreen.SETTINGS.statistic==TextureColorMath.Statistic.MEDIAN?"медиана":"среднее"),
                "Вычисление цвета PNG; после смены метода требуется пересчёт.",x+6,74,w-12,18,()->{
            TerrainMorphScreen.SETTINGS.statistic=TerrainMorphScreen.SETTINGS.statistic==TextureColorMath.Statistic.MEDIAN?TextureColorMath.Statistic.MEAN:TextureColorMath.Statistic.MEDIAN;host.refresh();});
        host.btn("Пересчитать текстуры","Запустить фоновый анализ ресурсов текущей сборки.",x+6,97,w-12,18,()->{host.helpMatchesCacheKey="";TexturePaletteAnalyzer.scan(MinecraftClient.getInstance(),TerrainMorphScreen.SETTINGS.statistic);});
        host.btn("Переход: "+(TerrainMorphScreen.SETTINGS.showGlazed?"с керамикой":"без керамики"),
                "Глазурованная керамика скрыта по умолчанию.",x+6,120,w-12,18,()->{TerrainMorphScreen.SETTINGS.showGlazed=!TerrainMorphScreen.SETTINGS.showGlazed;host.refresh();});
        int flightControlHalf = (w - 15) / 2;
        host.btn("WASD: " + TerrainMorphScreen.SETTINGS.cameraFlySpeed,
                "Базовая скорость полёта (блоков/с). Ctrl — ×3, Space/Shift — ×1,5. Нажмите для изменения (5–120).",
                x+6,145,flightControlHalf,18,()->{
                    TerrainMorphScreen.SETTINGS.cameraFlySpeed = TerrainMorphScreen.SETTINGS.cameraFlySpeed >= 120 ? 12 : Math.min(120, TerrainMorphScreen.SETTINGS.cameraFlySpeed + 12);
                    TerrainMorphScreen.savePreferences();host.refresh();
                });
        host.btn("Колесо: " + TerrainMorphScreen.SETTINGS.cameraStep,
                "Шаг перемещения к точке курсора при прокрутке в мире. Независимо от WASD.",
                x+9+flightControlHalf,145,w-15-flightControlHalf,18,()->{
                    TerrainMorphScreen.SETTINGS.cameraStep=TerrainMorphScreen.SETTINGS.cameraStep==20?1:Math.min(20,TerrainMorphScreen.SETTINGS.cameraStep+1);host.refresh();
                });

        host.btn("Модель: "+TerrainMorphScreen.SETTINGS.rampSpace.toUpperCase(Locale.ROOT),
                "OKLab: равномерная светлота и визуальная дистанция. OKLCH: кратчайший путь по тону с сохранением цветности. Промежуточный цвет округляется до существующего кубического блока.",
                x+6,170,w-12,19,()->{TerrainMorphScreen.SETTINGS.rampSpace=TerrainMorphScreen.SETTINGS.rampSpace.equals("oklab")?"oklch":"oklab";host.refresh();});
        host.btn("Ступеней: "+TerrainMorphScreen.SETTINGS.rampSteps,
                "Число блоков в автоматически созданном переходе, включая два выбранных крайних блока.",
                x+6,193,w-12,19,()->{TerrainMorphScreen.SETTINGS.rampSteps=switch(TerrainMorphScreen.SETTINGS.rampSteps){case 4->6;case 6->8;case 8->12;default->4;};host.refresh();});
        host.btn("Фактура: "+TerrainMorphScreen.SETTINGS.textureBias+"%",
                "Вес сходства неоднородности текстуры при автоподборе и умной сортировке. 0% — только OKLab. 60% — цвет и фактура; цвет остаётся приоритетом.",
                x+6,216,w-12,19,()->{TerrainMorphScreen.SETTINGS.textureBias=TerrainMorphScreen.SETTINGS.textureBias>=60?0:TerrainMorphScreen.SETTINGS.textureBias+15;host.refresh();});
        host.btn("Автопереход: края",
                "Сохраняет первый и последний блок; заменяет промежуточные на подходящие полноценные блоки из материалов текущего инструмента. Отмена — Ctrl+Alt+Z.",
                x+6,239,w-12,19,host::autoPaletteRamp);
        host.btn("Умный порядок ΔOK",
                "Минимизирует суммарные резкие переходы между соседними цветами в OKLab, учитывая фактуру. Первый и последний блок остаются на месте.",
                x+6,262,w-12,19,host::smartSortPalette);
        host.btn("Равные доли: 100%",
                "Распределяет глобальные 100% равномерно между всеми выбранными блоками. Не редактирует мир.",
                x+6,285,w-12,19,host::equalPaletteWeights);
        int half=(w-15)/2;
        host.btn("↶ Палитра", "Ctrl+Alt+Z — отменить изменение палитры, отдельно от истории блоков.",
                x+6,308,half,19,host::undoPalette);
        host.btn("Палитра ↷", "Ctrl+Alt+Y — вернуть изменение палитры.",
                x+9+half,308,w-15-half,19,host::redoPalette);
        host.btn("Взять блок (B)",
                "Наведи курсор на поверхность мира, затем нажми B. Подбирается настоящий полный блок без изменений мира.",
                x+6,331,w-12,19,host::sampleWorldBlock);
        if(!TerrainMorphScreen.SETTINGS.gradientStops.isEmpty()) {
            PerceptualPalette.Audit report=host.auditPalette();
            host.helpTips.add(new host.HelpTip(x+6,356,w-12,24,"Качество перехода: "+report.verdict()
                    +". Максимальное расстояние соседей ΔOK="+String.format(Locale.ROOT,"%.3f",report.largestJump())
                    +"; похожих пар: "+report.nearDuplicates()+". Это эвристика по текстурному цвету, а не гарантия результата в мире."));
        }
    }

    void helpWidgets() {
        int x=host.rx(),w=host.pw();
        
        String cacheKey=host.chosenHelpRgb()+":"+TerrainMorphScreen.SETTINGS.helpVariation+":"+TerrainMorphScreen.SETTINGS.helpColorWeight+":"+TerrainMorphScreen.SETTINGS.helpSearch+
                ":"+TerrainMorphScreen.SETTINGS.sourceMask+":"+TerrainMorphScreen.SETTINGS.sourceBlocks.hashCode()+":"+TerrainMorphScreen.SETTINGS.showGlazed+
                ":"+host.sampledHsvBlockId+":"+host.sampledHsvRgb+":"+host.sampledHsvStage+":"+TerrainMorphScreen.SETTINGS.wheelStage+
                ":"+TexturePaletteAnalyzer.revision();
        if(!cacheKey.equals(host.helpMatchesCacheKey)){
            host.helpMatches=host.matchesFor(host.chosenHelpRgb(),TerrainMorphScreen.HELP_RECOMMENDATIONS);
            host.helpMatchesCacheKey=cacheKey;
        }
        host.btn("Поиск: "+switch(TerrainMorphScreen.SETTINGS.helpSearch){
                    case "natural" -> "природные";
                    case "mask" -> "материалы кисти";
                    default -> "все безопасные";
                },
                "Все безопасные включают стекло, кораллы и необычные блоки. Природные: скалы, почва, песок, мох, дерево и листва. Нажми для смены фильтра.",
                x+6,53,w-12,21,()->{
                    TerrainMorphScreen.SETTINGS.helpSearch=switch(TerrainMorphScreen.SETTINGS.helpSearch){case "all"->"natural";case "natural"->"mask";default->"all";};
                    host.helpScroll=0;host.refresh();
                });
        // Always keep matches visible on this same page. There is no separate
        // recommendations screen: changing HSV simply refreshes this list.
        btn("Цвет: "+(TerrainMorphScreen.SETTINGS.wheelStage==0?"начальный":"конечный"),
                "Переключить цветовую точку. По двум точкам можно построить переход градиента.",
                x+6,79,w-12,20,()->{TerrainMorphScreen.SETTINGS.wheelStage=1-TerrainMorphScreen.SETTINGS.wheelStage;host.helpScroll=0;host.refresh();});
        host.btn(host.hsvEyedropperActive?"● Пипетка: выбери блок":"Пипетка HSV",
                "Выбери грань блока в мире. Если это полноценный блок, он станет первой рекомендацией; ещё семь будут подобраны по цвету и фактуре. Повторное нажатие или Esc отменяет выбор.",
                x+6,103,w-12,19,()->{
                    host.hsvEyedropperActive=!host.hsvEyedropperActive;
                    TerrainMorphClient.stopPaint();host.refresh();
                });
        int swatchX=HsvPanelLayout.paletteX(host.hsvX(),host.hsvSize());
        int swatchW=HsvPanelLayout.paletteWidth(host.pw(),host.hsvSize());
        int swatchY=HsvPanelLayout.palettePatchY(host.hsvY());
        int swatchH=HsvPanelLayout.palettePatchHeight(host.hsvSize());
        if(swatchW>=20) {
            String names = host.helpMatches.isEmpty()
                    ? "Нет текущих рекомендаций по HSV."
                    : "Рекомендованные материалы HSV-подбора: " + host.helpMatches.stream()
                        .map(match -> blockLabel(match.id()))
                        .limit(8)
                        .collect(java.util.stream.Collectors.joining(", "));
            host.helpTips.add(new host.HelpTip(swatchX,swatchY,swatchW,swatchH,names));
        }
        host.helpTips.add(new host.HelpTip(host.hsvX(),host.hsvY(),host.hsvSize(),host.hsvSize(),
                "HSV: насыщенность слева направо; яркость сверху вниз. Список найденных блоков расположен ниже ползунков."));
        host.helpTips.add(new host.HelpTip(host.hsvX(),host.hueY(),host.hsvSize(),12,
                "Hue — оттенок 0–359°. Перемещай маркер по цветной полосе."));
        for(int i=0;i<3;i++)host.helpTips.add(new host.HelpTip(host.hsvX(),HsvPanelLayout.rgbY(host.rgbY(),i)+10,host.pw()-22,11,
                "RGB-канал "+("RGB".charAt(i))+": числовое значение 0–255. RGB и HSV связаны."));
        for(int i=0;i<2;i++)host.helpTips.add(new host.HelpTip(host.hsvX(),HsvPanelLayout.textureY(host.rgbY(),i)+11,host.pw()-22,11,
                i==0?"Приоритет цвета: 100% — только цвет, 0% — только фактура."
                    :"Пестрота текстуры: 0% — почти однотонная; 100% — очень неоднородная. Подбирается характер текстуры, а не разброс мазка."));
        int headerY=HsvPanelLayout.matchesHeaderY(host.rgbY());
        int importWidth=Math.min(86,Math.max(57,w/3));
        host.btn("+ Все", "Добавить подходящие блоки в градиент. Режим импорта: "+host.importModeTitle(),
                x+w-importWidth-7,headerY,importWidth,18,host::importRecommendations);
        host.helpScroll=Math.clamp(host.helpScroll,0,host.maxHelpScroll());
        int columns=host.helpColumns();
        int cellWidth=HsvPanelLayout.cellWidth(w,columns);
        for(int slot=0;slot<host.helpVisibleRows();slot++) {
            int index=host.helpScroll+slot;
            if(index>=host.helpMatches.size())break;
            GradientHelp.Match match=host.helpMatches.get(index);
            String id=match.id();
            boolean added=TerrainMorphScreen.SETTINGS.gradientStops.contains(id);
            int bx=host.helpCellX(slot),by=host.helpCellY(slot);
            boolean sampled=id.equals(host.sampledHsvBlockId) && TerrainMorphScreen.SETTINGS.wheelStage==host.sampledHsvStage
                    && host.chosenHelpRgb()==host.sampledHsvRgb;
            host.btn("",(sampled?"ВЗЯТО ПИПЕТКОЙ · ":"ПОХОЖИЙ БЛОК · ")+blockLabel(id)
                    +(sampled?"":" · оценка похожести: "+Math.round((1-match.score())*100)+"%")
                    +". Нажми, чтобы "+(added?"выбрать уже добавленный блок":"добавить блок в градиент"),
                    bx,by,cellWidth,TerrainMorphScreen.HELP_ROW-2,()->host.addGradientStop(id));
        }
    }

    void presetWidgets() {
        int x=host.rx(),w=host.pw();
        host.presetNames=PresetLibrary.names();
        host.presetName=new TextFieldWidget(host.font(),x+6,43,w-12,19,Text.literal("Имя пресета"));
        host.presetName.setMaxLength(64);host.addEditorWidget(host.presetName);
        host.btn("Сохранить текущие настройки","Полный JSON-пресет создаётся в config/terrainmorph/presets текущего профиля Modrinth.",
                x+6,67,w-12,22,()->{
                    try {String name=host.presetName.getText();TerrainMorphScreen.savePreferences();PresetLibrary.save(name,TerrainMorphScreen.SETTINGS.prefPath());host.presetMessage="Сохранено: "+name;host.refresh();}
                    catch(Exception ex){host.presetMessage="Ошибка: "+ex.getMessage();}
                });
        for(int i=0;i<host.presetNames.size()&&i<7;i++) {
            final String name=host.presetNames.get(i);
            int y=101+i*33;
            String label=name.length()>23?name.substring(0,22)+"…":name;
            host.btn(label,"Загрузить полный пресет, восстановить маски, градиент и параметры кисти.",x+6,y,w-42,28,()->{
                try {PresetLibrary.load(name,TerrainMorphScreen.SETTINGS.prefPath());TerrainMorphScreen.loadPreferences();TerrainMorphScreen.sync(MinecraftClient.getInstance());host.presetMessage="Загружен: "+name;host.refresh();}
                catch(Exception ex){host.presetMessage="Ошибка: "+ex.getMessage();}
            });
            host.btn("×","Удалить JSON-файл пресета: "+name,x+w-31,y,25,28,()->{
                try {PresetLibrary.delete(name);host.presetMessage="Удалён: "+name;host.refresh();}
                catch(Exception ex){host.presetMessage="Ошибка: "+ex.getMessage();}
            });
        }
    }

    void maskRightWidgets() {
        int x=host.rx(),w=host.pw();
        host.btn("Выбрать блоки маски", "Выбери блоки, на которых можно работать, либо которые нужно исключить. Это НЕ материалы замены.",
                x+7,73,w-14,24,()->host.openMaskDialog("source"));
        String currentMode=MaskModeOptions.buttonLabel(TerrainMorphScreen.SETTINGS.sourceMask);
        host.btn(currentMode,
                "Выбрать действие для отмеченных блоков: трогать только их или все блоки, кроме них. Пустой список не ограничивает рисование в обоих режимах.",
                x+7,MaskPageLayout.MODE_BUTTON_Y,w-14,MaskPageLayout.MODE_BUTTON_HEIGHT,
                ()->host.openOptionMenu("source_mask_mode",x+7,MaskPageLayout.MODE_BUTTON_Y,w-14));
        int clearX=x+w-31;
        int clearY=host.maskSelectedListTop()-3;
        host.btn("×", "Очистить весь список выбранных блоков маски. Рисование не изменяется, когда список пуст.",
                clearX,clearY,21,19,()->TerrainMorphScreen.clearSourceBlocks());
        // The height button's label is drawn next to its checkbox, not under it.
        btn("",
                "Ограничение высоты Y для всех кистей. Выключено по умолчанию.",
                x+7,MaskPageLayout.HEIGHT_BUTTON_Y,w-14,MaskPageLayout.HEIGHT_BUTTON_HEIGHT,()->{
                    TerrainMorphScreen.SETTINGS.heightMaskEnabled=!TerrainMorphScreen.SETTINGS.heightMaskEnabled;
                    TerrainMorphScreen.SETTINGS.send("terrainfx height-mask "+(TerrainMorphScreen.SETTINGS.heightMaskEnabled ? 1 : 0));
                    TerrainMorphScreen.savePreferences();host.refresh();
                });
        if(TerrainMorphScreen.SETTINGS.heightMaskEnabled) {
            host.helpTips.add(new host.HelpTip(x+7,MaskPageLayout.LOWER_LABEL_Y,w-14,35,
                    "Нижняя граница Y, включительно. Перетащи ползунок, чтобы изменить высоту."));
            host.helpTips.add(new host.HelpTip(x+7,MaskPageLayout.UPPER_LABEL_Y,w-14,35,
                    "Верхняя граница Y, включительно. Перетащи ползунок, чтобы изменить высоту."));
        }
    }

    void biomeWidgets() {
        int x=host.toolX()+4;
        int y=host.brushShapeButtonY()+27;
        int w=host.toolW()-10;
        ButtonWidget biomeButton=host.addEditorWidget(ButtonWidget.builder(Text.empty(),b->
                host.openOptionMenu("biome_select",x,y,w)).dimensions(x,y,w,24).build());
        host.compactLabels.add(new CompactLabel(biomeButton,"Биом: "+TerrainMorphScreen.biomeLabel(TerrainMorphScreen.SETTINGS.biome)+" ▾",false));
        host.helpTips.add(new host.HelpTip(x,y,w,24,
                "Выбор биома для кисти. Список открывается в одной табличке и включает больше биомов, чем быстрые кнопки прежней версии."));
    }

}
