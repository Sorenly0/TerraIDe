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
import ru.gravityforest.terrainmorph.core.PixelRuns;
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


/** Draws editor panels and overlays in the original ordered layers. */
final class EditorScreenRenderer {
    private final TerrainMorphScreen host;
    private final PixelRuns hsvRuns=new PixelRuns(),patchRuns=new PixelRuns();
    EditorScreenRenderer(TerrainMorphScreen host){this.host=host;}
    void render(DrawContext context, int mouseX, int mouseY, float delta) {
        EditorRenderMetrics.beginGui();
        EditorViewport.Area viewport = EditorViewport.area(host.width, host.height);
        int leather = EditorPalette.BACKDROP;
        context.fill(0,0,viewport.left(),host.height,leather);
        context.fill(viewport.right(),0,host.width,host.height,leather);
        context.fill(viewport.left(),0,viewport.right(),viewport.top(),leather);
        context.fill(viewport.left(),viewport.bottom(),viewport.right(),host.height,leather);
        context.fill(viewport.left()-1,viewport.top()-1,viewport.left(),viewport.bottom()+1,TerrainMorphScreen.BORDER);
        context.fill(viewport.right(),viewport.top()-1,viewport.right()+1,viewport.bottom()+1,TerrainMorphScreen.BORDER);
        context.fill(viewport.left(),viewport.top()-1,viewport.right(),viewport.top(),TerrainMorphScreen.BORDER);
        context.fill(viewport.left(),viewport.bottom(),viewport.right(),viewport.bottom()+1,TerrainMorphScreen.BORDER);
        if(TerrainMorphClient.paintProgressVisible()) {
            int progress=TerrainMorphClient.paintPercent();
            int barW=Math.min(320,Math.max(160,viewport.right()-viewport.left()-40));
            int px=(viewport.left()+viewport.right()-barW)/2;
            int py=viewport.bottom()-53;
            context.fill(px-9,py-23,px+barW+9,py+22,0xE51A232A);
            context.fill(px-9,py-23,px+barW+9,py-21,TerrainMorphScreen.BOOK_GOLD);
            host.drawFittedReadableText(context,"Применение кисти: "+progress+"%",
                    px,py-15,barW,TerrainMorphScreen.WHITE,0.92f);
            context.fill(px,py+2,px+barW,py+12,EditorPalette.RAISED);
            context.fill(px,py+2,px+(int)(barW*(progress/100.0)),py+12,EditorPalette.ACCENT);
        }
        int lx = host.toolX();
        
        boolean hasColorOption = TerrainMorphScreen.SETTINGS.category.equals("Цвет") && (TerrainMorphScreen.SETTINGS.tool.equals("harmony") || TerrainMorphScreen.SETTINGS.tool.equals("temperature") || TerrainMorphScreen.SETTINGS.tool.equals("saturation"));
        int extra = TerrainMorphScreen.SETTINGS.category.equals("Природа") ? 52 : TerrainMorphScreen.SETTINGS.tool.equals("temperature") ? 62
                : hasColorOption || host.isNeighborTool() && !TerrainMorphScreen.SETTINGS.tool.equals("blend_scatter") ? 44 : 25;
        int bottom = Math.min(host.height - 4, TerrainMorphScreen.SETTINGS.category.equals("Маски") ? 207 : host.actionsY() + extra);
        drawBookFrame(context,host.listX()-3,5,host.listW()+4,host.height-10,false);
        drawBookFrame(context,host.toolX()-5,5,host.toolW()+7,host.height-10,true);
        // Keep the entire section title on one line, even with a wider Cyrillic font.
        drawToolListHeading(context,"ИНСТРУМЕНТЫ",host.listX()+3,14,Math.max(8,host.listW()-10));
        context.fill(host.listX()+3,30,host.listX()+host.listW()-8,31,TerrainMorphScreen.BOOK_GOLD);
        host.drawReadableText(context,host.font(),
                host.font().trimToWidth("TerraIDE 0.7.82",Math.max(60,host.toolW()-34)),host.toolX()+4,13,TerrainMorphScreen.WHITE);
        int titleWidth=Math.max(28,host.toolW()-12);
        host.drawFittedReadableText(context,TerrainMorphScreen.toolName(),host.toolX()+4,26,titleWidth,TerrainMorphScreen.ACCENT,1.0f);
        host.drawScaledReadableText(context,"ОБЩИЕ",host.toolX()+4,host.parameterTop()-16,TerrainMorphScreen.MUTED,0.82f);
        if(host.activeSliders().length>host.commonSliderCount()) {
            int divider=host.toolSectionTop()-10;
            if(divider>125&&divider<host.historyTop()-8){
                context.fill(host.toolX()+4,divider,host.toolX()+host.toolW()-5,divider+1,TerrainMorphScreen.BORDER);
                host.drawScaledReadableText(context,host.font().trimToWidth("ПАРАМЕТРЫ ИНСТРУМЕНТА",Math.max(60,host.toolW()-12)),host.toolX()+4,divider+3,TerrainMorphScreen.MUTED,0.84f);
            }
        }
        int yTop = host.parameterTop();
        context.fill(lx + 2, yTop - 7, lx + host.toolW() - 1, yTop - 6, EditorPalette.ACTIVE);
        for (int row = 0; row < host.activeSliders().length; row++) {
            int type = host.activeSliders()[row];
            int y = host.sliderY(row);
            if(y<host.parameterTop() || y+TerrainMorphScreen.SLIDER_ROW>host.historyTop()-5)continue;
            if(row>=host.commonSliderCount() && (y<host.toolSectionTop() || y+TerrainMorphScreen.SLIDER_ROW>host.toolSectionBottom()))continue;
            String value = host.sliderValue(type);
            int valueWidth = host.font().getWidth(EditorFont.body(value));
            int labelWidth = Math.max(20, host.sliderWidth() - valueWidth - 12);
            String name = host.sliderName(type);
            host.drawFittedReadableText(context,name,host.sliderLeft(),y,labelWidth,TerrainMorphScreen.WHITE,1.0f);
            host.drawReadableText(context,host.font(),value,
                    host.sliderLeft() + host.sliderWidth() - valueWidth, y, TerrainMorphScreen.ACCENT);
            int barY = y + EditorSliderLayout.BAR_OFFSET;
            context.fill(host.sliderLeft(), barY, host.sliderLeft() + host.sliderWidth(), barY + EditorSliderLayout.BAR_HEIGHT, EditorPalette.RAISED);
            int knob = host.sliderLeft() + (int)Math.round(host.sliderProgress(type) * host.sliderWidth());
            context.fill(host.sliderLeft(), barY, knob, barY + EditorSliderLayout.BAR_HEIGHT, EditorPalette.ACCENT);
            context.fill(knob - 2, barY - 2, knob + 2, barY + 5, TerrainMorphScreen.ACCENT);
        }
        if (TerrainMorphScreen.biomeMode() && host.actionsY()+3<host.height-125) {
            int textX=lx+4;
            int textWidth=Math.max(16,host.toolW()-17);
            int textBottom=host.toolSectionBottom();
            if(host.actionsY()+11<=textBottom)
                host.drawFittedReadableText(context,"РЕЗУЛЬТАТ СМЕНЫ БИОМА",
                        textX,host.actionsY()+2,textWidth,TerrainMorphScreen.ACCENT,1.0f);
            int infoY=host.actionsY()+25;
            if(infoY+9<=textBottom) {
                int nextY=drawWrappedPanelText(context,EditorOperationFeedback.biomeFeedback(),
                        textX,infoY,textWidth,textBottom,TerrainMorphScreen.MUTED);
                drawWrappedPanelText(context,"Проверка: F3 → Biome · Ctrl+Z не отменяет",
                        textX,nextY+2,textWidth,textBottom,TerrainMorphScreen.ACCENT);
            }
        }
        
        renderInlineGradient(context);
        if(host.maxToolScroll()>0){
            int top=host.listScrollbarTop(),track=host.listScrollbarHeight(),visible=Math.max(1,host.height-44);
            int thumb=Math.max(12,Math.min(track,(int)Math.round(track*visible/(double)(visible+host.maxToolScroll()))));
            int sy=top+(int)Math.round((track-thumb)*host.toolListScroll/(double)host.maxToolScroll());
            context.fill(host.listX()+host.listW()-6,top,host.listX()+host.listW()-3,top+track,EditorPalette.BORDER);
            context.fill(host.listX()+host.listW()-6,sy,host.listX()+host.listW()-3,sy+thumb,TerrainMorphScreen.ACCENT);
        }
        if(host.maxSettingsScroll()>0 && host.settingsScrollbarHeight()>0){
            int top=host.settingsScrollbarTop(),track=host.settingsScrollbarHeight();
            int visible=Math.max(1,host.toolSectionBottom()-host.toolSectionTop());
            int thumb=Math.max(12,Math.min(track,(int)Math.round(track*visible/(double)(visible+host.maxSettingsScroll()))));
            int sy=top+(int)Math.round((track-thumb)*host.settingsScroll/(double)host.maxSettingsScroll());
            context.fill(host.toolX()+host.toolW()-8,top,host.toolX()+host.toolW()-5,top+track,EditorPalette.BORDER);
            context.fill(host.toolX()+host.toolW()-8,sy,host.toolX()+host.toolW()-5,sy+thumb,TerrainMorphScreen.ACCENT);
        }
        
        int reportY=host.historyTop();
        context.fill(host.toolX()+1,reportY,host.toolX()+host.toolW(),host.height-5,TerrainMorphScreen.PANEL_ALT);
        context.fill(host.toolX()+3,reportY+1,host.toolX()+host.toolW()-3,reportY+2,TerrainMorphScreen.BORDER);
        String status=TerrainMorphClient.historyBusy()?"ОБРАБОТКА":TerrainMorphScreen.OPERATIONS.currentIndex()<0?"НАЧАЛО":
                "№ "+(TerrainMorphScreen.OPERATIONS.currentIndex()+1)+" / "+TerrainMorphScreen.OPERATIONS.size();
        host.drawScaledReadableText(context,"ИСТОРИЯ",host.toolX()+5,reportY+6,TerrainMorphScreen.ACCENT,0.84f);
        host.drawScaledReadableText(context,status,host.toolX()+5,reportY+17,TerrainMorphScreen.MUTED,0.80f);
        int historyRows=host.historyRows();
        int maxLogScroll=Math.max(0,TerrainMorphScreen.OPERATIONS.size()-historyRows);
        host.operationScroll=Math.clamp(host.operationScroll,0,maxLogScroll);
        for(int row=0;row<historyRows;row++){
            int index=TerrainMorphScreen.OPERATIONS.size()-1-host.operationScroll-row;
            if(index<0)break;
            OperationTimeline.Action op=TerrainMorphScreen.OPERATIONS.get(index);
            int yy=reportY+31+row*14;
            if(index==TerrainMorphScreen.OPERATIONS.currentIndex())context.fill(host.toolX()+4,yy-2,
                    host.toolX()+host.toolW()-13,yy+12,EditorPalette.RAISED);
            int color=TerrainMorphScreen.OPERATIONS.isApplied(index)?TerrainMorphScreen.WHITE:EditorPalette.MUTED;
            host.drawFittedReadableText(context,op.abbreviation(),host.toolX()+8,yy,
                    Math.max(20,host.toolW()-31-host.font().getWidth(EditorFont.body(String.valueOf(op.changedBlocks())))),
                    color,1.0f);
            String qty=String.valueOf(op.changedBlocks());
            host.drawReadableText(context,host.font(),qty,host.toolX()+host.toolW()-17-host.font().getWidth(EditorFont.body(qty)),yy,
                    index==TerrainMorphScreen.OPERATIONS.currentIndex()?TerrainMorphScreen.ACCENT:color);
        }
        int trackTop=reportY+30,trackH=historyRows*14;
        context.fill(host.toolX()+host.toolW()-10,trackTop,host.toolX()+host.toolW()-6,trackTop+trackH,EditorPalette.RAISED);
        int thumbH=Math.max(9,(int)Math.round(trackH*historyRows/(double)Math.max(historyRows,TerrainMorphScreen.OPERATIONS.size())));
        int thumbY=trackTop+(maxLogScroll==0?0:(int)Math.round((trackH-thumbH)*host.operationScroll/(double)maxLogScroll));
        context.fill(host.toolX()+host.toolW()-10,thumbY,host.toolX()+host.toolW()-6,thumbY+thumbH,TerrainMorphScreen.ACCENT);
        
        int px=host.rx(), panelW=host.pw();
        int buttonsBottom=host.gradientEditorOpen?host.gradientPreviewY()+19:host.height-8;
        int panelBottom=host.height-4;
        drawBookFrame(context,px-3,5,panelW+5,panelBottom-5,true);
        if (TerrainMorphScreen.SETTINGS.rightPanel.equals("masks")) {
            String maskSummary="МАСКА: "+(TerrainMorphScreen.SETTINGS.sourceMask.equals(SourceBlockMask.ONLY)?"только":"исключить")+" ("+TerrainMorphScreen.SETTINGS.sourceBlocks.size()+")";
            host.drawFittedReadableText(context,maskSummary,px+7,34,panelW-15,TerrainMorphScreen.ACCENT,1.0f);
        }
        
        px=host.rx();panelW=host.pw();
        if(TerrainMorphScreen.SETTINGS.rightPanel.equals("masks")) {
            int textX=px+9;
            int textWidth=Math.max(20,panelW-20);
            host.drawFittedReadableText(context,"МАСКА ПО БЛОКУ",textX,52,textWidth,TerrainMorphScreen.ACCENT,0.92f);
            if(TerrainMorphScreen.SETTINGS.heightMaskEnabled) {
                int sx=px+9,sw=Math.max(20,panelW-18);
                host.drawFittedReadableText(context,"Нижняя Y: " + TerrainMorphScreen.SETTINGS.natureMinY,
                        textX,MaskPageLayout.LOWER_LABEL_Y,textWidth,TerrainMorphScreen.WHITE,0.86f);
                context.fill(sx,MaskPageLayout.LOWER_SLIDER_Y,sx+sw,MaskPageLayout.LOWER_SLIDER_Y+5,EditorPalette.RAISED);
                int minX=sx+(int)Math.round(sw*(TerrainMorphScreen.SETTINGS.natureMinY+64)/384.0);
                context.fill(sx,MaskPageLayout.LOWER_SLIDER_Y,minX,MaskPageLayout.LOWER_SLIDER_Y+5,EditorPalette.ACCENT);
                context.fill(minX-2,MaskPageLayout.LOWER_SLIDER_Y-4,minX+2,MaskPageLayout.LOWER_SLIDER_Y+10,TerrainMorphScreen.ACCENT);
                host.drawFittedReadableText(context,"Верхняя Y: " + TerrainMorphScreen.SETTINGS.natureMaxY,
                        textX,MaskPageLayout.UPPER_LABEL_Y,textWidth,TerrainMorphScreen.WHITE,0.86f);
                context.fill(sx,MaskPageLayout.UPPER_SLIDER_Y,sx+sw,MaskPageLayout.UPPER_SLIDER_Y+5,EditorPalette.RAISED);
                int maxX=sx+(int)Math.round(sw*(TerrainMorphScreen.SETTINGS.natureMaxY+64)/384.0);
                context.fill(sx,MaskPageLayout.UPPER_SLIDER_Y,maxX,MaskPageLayout.UPPER_SLIDER_Y+5,EditorPalette.ACCENT);
                context.fill(maxX-2,MaskPageLayout.UPPER_SLIDER_Y-4,maxX+2,MaskPageLayout.UPPER_SLIDER_Y+10,TerrainMorphScreen.ACCENT);
            }
            host.clampMaskSelectedScroll();
            int listTop=host.maskSelectedListTop();
            // The selection count is already displayed in the mask header.
            // Give the entire area below the Y controls to the selected-block list.
            context.fill(textX,listTop-9,textX+textWidth,listTop-8,TerrainMorphScreen.BORDER);
            int listBottom=host.maskSelectedListBottom();
            int listBoxY=listTop+16;
            int listBoxH=Math.max(34,listBottom-listBoxY);
            int listBoxX=textX;
            int listBoxW=textWidth;
            host.drawFittedReadableText(context,"Блоки маски",textX,listTop,textWidth,TerrainMorphScreen.ACCENT,0.88f);
            context.fill(listBoxX,listBoxY,listBoxX+listBoxW,listBoxY+listBoxH,0x3A101A22);
            context.fill(listBoxX,listBoxY,listBoxX+listBoxW,listBoxY+1,TerrainMorphScreen.BORDER);
            context.fill(listBoxX,listBoxY+listBoxH-1,listBoxX+listBoxW,listBoxY+listBoxH,TerrainMorphScreen.BORDER);
            context.fill(listBoxX,listBoxY,listBoxX+1,listBoxY+listBoxH,TerrainMorphScreen.BORDER);
            context.fill(listBoxX+listBoxW-1,listBoxY,listBoxX+listBoxW,listBoxY+listBoxH,TerrainMorphScreen.BORDER);
            java.util.List<String> entries=host.maskSelectedEntries();
            int innerX=listBoxX+4;
            int innerW=Math.max(24,listBoxW-8);
            int rowHeight=19;
            int visibleRows=host.maskSelectedListRows();
            int contentX=innerX;
            int contentW=innerW;
            boolean showScrollbar=entries.size()>visibleRows;
            if(showScrollbar) contentW-=8;
            if(entries.isEmpty()) {
                host.drawFittedReadableText(context,"Здесь появится список",contentX,listBoxY+8,contentW,EditorPalette.MUTED,0.82f);
                host.drawFittedReadableText(context,"выбранных блоков маски.",contentX,listBoxY+22,contentW,EditorPalette.MUTED,0.82f);
            } else {
                int start=host.maskSelectedScroll;
                int end=Math.min(entries.size(),start+visibleRows);
                for(int i=start;i<end;i++) {
                    int rowY=listBoxY+4+(i-start)*rowHeight;
                    String id=entries.get(i);
                    if(((i-start)&1)==0) context.fill(contentX,rowY-1,contentX+contentW,rowY+17,0x22141E26);
                    Identifier parsed=Identifier.tryParse(id);
                    if(parsed!=null && Registries.BLOCK.containsId(parsed)) context.drawItem(host.itemIcon(id),contentX+1,rowY+1);
                    String label=blockLabel(id);
                    host.drawFittedReadableText(context,label,contentX+23,rowY+2,contentW-25,TerrainMorphScreen.WHITE,0.84f);
                }
            }
            if(showScrollbar) {
                int maskTrackX=listBoxX+listBoxW-6;
                int maskTrackY=listBoxY+4;
                int maskTrackH=listBoxH-8;
                context.fill(maskTrackX,maskTrackY,maskTrackX+3,maskTrackY+maskTrackH,EditorPalette.RAISED);
                int maskMaxScroll=Math.max(1,entries.size()-visibleRows);
                int maskThumbH=Math.max(12,(int)Math.round(maskTrackH*(visibleRows/(double)entries.size())));
                int maskThumbTravel=Math.max(0,maskTrackH-maskThumbH);
                int maskThumbY=maskTrackY+(maskMaxScroll==0?0:(int)Math.round(maskThumbTravel*(host.maskSelectedScroll/(double)maskMaxScroll)));
                context.fill(maskTrackX,maskThumbY,maskTrackX+3,maskThumbY+maskThumbH,TerrainMorphScreen.ACCENT);
            }
        }
        if (TerrainMorphScreen.SETTINGS.rightPanel.equals("help"))drawHelpWheel(context);
        if (TerrainMorphScreen.SETTINGS.rightPanel.equals("settings")) {
            if(!TerrainMorphScreen.SETTINGS.gradientStops.isEmpty()) {
                PerceptualPalette.Audit quality=host.auditPalette();
                host.drawReadableText(context, host.font(), "ΔOK max "+String.format(Locale.ROOT,"%.3f",quality.largestJump()),px+8,356,TerrainMorphScreen.ACCENT);
                host.drawFittedReadableText(context,quality.verdict(),px+8,370,panelW-16,TerrainMorphScreen.MUTED,1.0f);
            }
        }
        if (host.gradientEditorOpen && !host.paletteNotice.isBlank()) {
            String brief=host.paletteNotice;
            if(host.font().getWidth(brief)>panelW-14)
                brief=host.font().trimToWidth(brief,panelW-26)+"…";
            int noteY=host.gradientPreviewY()+18;
            if(noteY+11<host.height-5) host.drawReadableText(context, host.font(),brief,px+7,noteY,TerrainMorphScreen.ACCENT);
        }
        if (TerrainMorphScreen.SETTINGS.rightPanel.equals("presets")) {
            drawWrappedPanelText(context,host.presetMessage,px+6,335,panelW-13,
                    Math.min(host.height-8,399),TerrainMorphScreen.ACCENT);
        }
        
        host.lockBackgroundWidgets();
        host.baseRender(context,mouseX,mouseY,delta);
        drawCompactLabels(context);
        if("masks".equals(TerrainMorphScreen.SETTINGS.rightPanel)) {
            // The button is clickable as before, but its checkbox has a reserved area.
            int buttonX=host.rx()+7;
            int checkX=buttonX+11,checkY=MaskPageLayout.HEIGHT_BUTTON_Y+7;
            context.fill(checkX,checkY,checkX+10,checkY+10,TerrainMorphScreen.BOOK_GOLD);
            context.fill(checkX+1,checkY+1,checkX+9,checkY+9,TerrainMorphScreen.PANEL);
            if(TerrainMorphScreen.SETTINGS.heightMaskEnabled) {
                context.fill(checkX+2,checkY+4,checkX+5,checkY+7,EditorPalette.ACCENT);
                context.fill(checkX+5,checkY+2,checkX+8,checkY+7,EditorPalette.ACCENT);
            }
            int labelX=buttonX+32;
            int labelWidth=Math.max(15,host.pw()-53);
            host.drawFittedReadableText(context,"Ограничение",labelX,
                    MaskPageLayout.HEIGHT_BUTTON_Y+3,labelWidth,TerrainMorphScreen.WHITE,0.88f);
            host.drawFittedReadableText(context,"высоты Y",labelX,
                    MaskPageLayout.HEIGHT_BUTTON_Y+13,labelWidth,TerrainMorphScreen.WHITE,0.88f);
        }

        for(RecentBlockWidget entry:host.recentBlockWidgets){
            ButtonWidget cell=entry.widget();
            int cx=cell.getX(),cy=cell.getY(),cw=cell.getWidth(),ch=cell.getHeight();
            context.fill(cx,cy,cx+cw,cy+ch,TerrainMorphScreen.SETTINGS.paintBlock.equals(entry.id())?EditorPalette.ACTIVE:EditorPalette.PANEL);
            int edge=TerrainMorphScreen.SETTINGS.paintBlock.equals(entry.id())?EditorPalette.ACCENT:TerrainMorphScreen.BOOK_GOLD;
            context.fill(cx,cy,cx+cw,cy+1,edge);
            context.fill(cx,cy,cx+1,cy+ch,edge);
            context.fill(cx+cw-1,cy,cx+cw,cy+ch,edge);
            context.fill(cx,cy+ch-1,cx+cw,cy+ch,edge);
        }
        
        Identifier paintKey=Identifier.tryParse(TerrainMorphScreen.SETTINGS.paintBlock);
        if(ToolMaterialPolicy.hasExplicitBlockPicker(TerrainMorphScreen.SETTINGS.tool) && paintKey!=null && Registries.BLOCK.containsId(paintKey)) {
            context.drawItem(host.itemIcon(paintKey.toString()),host.toolX()+7,42);
        }
        List<String> recentItems=ToolMaterialPolicy.hasExplicitBlockPicker(TerrainMorphScreen.SETTINGS.tool)
                ? new ArrayList<>(TerrainMorphScreen.RECENT_BLOCKS) : List.of();
        int recentCellWidth=host.recentCellWidth();
        int from=Math.min(TerrainMorphScreen.recentPage,recentItems.size());
        for(int i=0;i<host.recentVisibleCount() && from+i<recentItems.size();i++) {
            Identifier key=Identifier.tryParse(recentItems.get(from+i));
            if(key!=null && Registries.BLOCK.containsId(key)) {
                int itemX=host.recentRowX()+i*(recentCellWidth+host.recentGap());
                context.getMatrices().pushMatrix();
                float scale=Math.min(1.0f,(recentCellWidth-2)/16.0f);
                context.getMatrices().translate(itemX+1,host.recentRowY()+2);
                context.getMatrices().scale(scale,scale);
                context.drawItem(host.itemIcon(key.toString()),0,0);
                context.getMatrices().popMatrix();
            }
        }
        if(ToolMaterialPolicy.hasExplicitBlockPicker(TerrainMorphScreen.SETTINGS.tool) && host.maxRecentOffset()>0){
            int trackX=host.recentTrackX(), trackY=host.recentTrackY(), trackW=host.recentTrackW();
            context.fill(trackX,trackY,trackX+trackW,trackY+3,EditorPalette.RAISED);
            int thumb=Math.max(12,(int)Math.round(trackW*(host.recentVisibleCount()/(double)Math.max(host.recentVisibleCount(),recentItems.size()))));
            int thumbX=trackX+(host.maxRecentOffset()==0?0:(int)Math.round((trackW-thumb)*TerrainMorphScreen.recentPage/(double)host.maxRecentOffset()));
            context.fill(trackX,trackY,thumbX+thumb,trackY+3,EditorPalette.ACCENT);
            context.fill(thumbX,trackY-1,thumbX+thumb,trackY+4,TerrainMorphScreen.ACCENT);
        }
        drawVerticalTools(context);
        drawToolGlyphs(context);
        drawTabGlyphs(context);
        drawCategoryIcons(context);

        if(TerrainMorphScreen.SETTINGS.rightPanel.equals("help")) {
            int columns=host.helpColumns();
            int cellWidth=HsvPanelLayout.cellWidth(host.pw(),columns);
            for(int slot=0;slot<host.helpVisibleRows();slot++) {
                int index=host.helpScroll+slot;
                if(index>=host.helpMatches.size())break;
                String id=host.helpMatches.get(index).id();
                int bx=host.helpCellX(slot),by=host.helpCellY(slot);
                boolean added=TerrainMorphScreen.SETTINGS.gradientStops.contains(id);
                if(added)context.fill(bx+1,by+1,bx+3,by+TerrainMorphScreen.HELP_ROW-3,TerrainMorphScreen.ACCENT);
                Identifier parsed=Identifier.tryParse(id);
                if(parsed!=null && Registries.BLOCK.containsId(parsed))
                    context.drawItem(host.itemIcon(id),bx+3,by+2);
                boolean sampled=id.equals(host.sampledHsvBlockId) && TerrainMorphScreen.SETTINGS.wheelStage==host.sampledHsvStage
                        && host.chosenHelpRgb()==host.sampledHsvRgb;
                host.drawFittedReadableText(context,(sampled?"★ ":added?"✓ ":"")+blockLabel(id),
                        bx+21,by+6,Math.max(8,cellWidth-24),(added||sampled)?TerrainMorphScreen.ACCENT:TerrainMorphScreen.WHITE,0.83f);
            }
        }
        renderEditorTip(context,mouseX,mouseY);
        // Gradient palette now renders inline in tool settings.
        if(host.optionMenuKind!=null){
            context.fill(0,0,host.width,host.height,0x75000000);
            String[] labels=OptionMenuChoices.optionMenuLabels(host.optionMenuKind);
            int rowH=18;
            int menuH=labels.length*rowH;
            drawBookFrame(context,host.optionMenuX-1,host.optionMenuY+16,host.optionMenuW+2,menuH+2,false);
            for(int i=0;i<labels.length;i++){
                int yy=host.optionMenuY+17+i*rowH;
                boolean currentMaskChoice="source_mask_mode".equals(host.optionMenuKind)
                        && TerrainMorphScreen.SETTINGS.sourceMask.equals(MaskModeOptions.modeForIndex(i));
                context.fill(host.optionMenuX,yy,host.optionMenuX+host.optionMenuW,yy+rowH-1,
                        currentMaskChoice?EditorPalette.ACTIVE:i%2==0?TerrainMorphScreen.PANEL_ALT:TerrainMorphScreen.PANEL);
                if("source_mask_mode".equals(host.optionMenuKind)) {
                    host.drawFittedReadableText(context,(currentMaskChoice?"● ":"")+labels[i],
                            host.optionMenuX+6,yy+5,host.optionMenuW-12,currentMaskChoice?TerrainMorphScreen.ACCENT:TerrainMorphScreen.WHITE,0.9f);
                } else {
                    host.drawFittedReadableText(context,labels[i],host.optionMenuX+6,yy+5,
                            host.optionMenuW-12,TerrainMorphScreen.WHITE,1.0f);
                }
            }
        }
        if(host.picker.mode!=null){
            context.fill(0,0,host.width,host.height,0x99000000);
            host.drawMaskDialog(context);
            if(host.maskSearch!=null)host.maskSearch.render(context,mouseX,mouseY,delta);
        }
        if(host.manualOpen){context.fill(0,0,host.width,host.height,0x99000000);host.drawManual(context);}
        if(host.natureEnvironmentOpen){context.fill(0,0,host.width,host.height,0x99000000);drawEnvironmentDialog(context);}
        // Warnings are on-screen only. Normal brush activity never spams chat.
        if (!host.anyModalOpen() && TerrainMorphClient.strokeQueueLimitReached()) {
            String warning = "Лимит точек мазка: отпусти ПКМ, чтобы применить накопленное";
            int x=viewport.left()+8, y=viewport.top()+28;
            int labelWidth=Math.min(host.font().getWidth(warning)+10,viewport.width()-12);
            context.fill(x-4,y-3,x+labelWidth,y+13,0xC1000000);
            host.drawReadableText(context,host.font(),host.font().trimToWidth(warning,Math.max(12,labelWidth-8)),x,y,EditorPalette.WARNING);
        }
        String paintNotice=TerrainMorphClient.paintNotice();
        if (paintNotice!=null && !host.anyModalOpen() && !TerrainMorphClient.strokeQueueLimitReached()) {
            int x=viewport.left()+8, y=viewport.top()+28;
            int labelWidth=Math.min(host.font().getWidth(paintNotice)+10,Math.max(20,viewport.width()-12));
            context.fill(x-4,y-3,x+labelWidth,y+13,0xD0000000);
            host.drawReadableText(context,host.font(),host.font().trimToWidth(paintNotice,Math.max(12,labelWidth-8)),x,y,EditorPalette.WARNING);
        }
        if (EditorRenderMetrics.isEnabled() && !host.anyModalOpen()) {
            String timings = EditorRenderMetrics.display();
            int x = viewport.left() + 8;
            int y = viewport.bottom() - 18;
            int labelWidth = Math.min(host.font().getWidth(timings) + 10, viewport.width() - 12);
            context.fill(x - 4, y - 3, x + labelWidth, y + 13, 0xB7000000);
            host.drawReadableText(context, host.font(), timings, x, y, EditorPalette.MUTED);
        }
        if (EditorRenderMetrics.isEnabled() && !host.anyModalOpen()) {
            String resources = EditorResourceMetrics.display();
            double blitGpu = EditorGpuBlitTimer.lastMilliseconds();
            String info = resources + (blitGpu >= 0 ? String.format(Locale.ROOT, " | GPU blit %.3f мс", blitGpu) : "");
            int x = viewport.left() + 8;
            int y = viewport.bottom() - (EditorWorldViewportTarget.isEnabled() ? 50 : 34);
            int available = Math.max(16, viewport.width() - 12);
            if (host.font().getWidth(info) > available) info = host.font().trimToWidth(info, available);
            context.fill(x - 4, y - 3, x + Math.min(available,host.font().getWidth(info) + 10), y + 13, 0xB7000000);
            host.drawReadableText(context, host.font(), info, x, y, EditorPalette.ACCENT);
            String brush=host.font().trimToWidth(EditorRenderMetrics.brushDisplay(),available);
            if(!brush.isEmpty()) {
                context.fill(x-4,y-19,x+host.font().getWidth(brush)+6,y-3,0xB7000000);
                host.drawReadableText(context,host.font(),brush,x,y-16,EditorPalette.MUTED);
            }
        }
        EditorRenderMetrics.endGui();
    }

    void drawBookFrame(DrawContext context,int x,int y,int w,int h,boolean spine) {
        EditorBookRenderer.frame(context,x,y,w,h,spine);
    }

    void drawPalettePatchPreview(DrawContext context) {
        int x=host.rx()+8,y=123,w=host.pw()-16;
        host.drawFittedReadableText(context,TerrainMorphScreen.SETTINGS.tool.equals("gradient_brush")
                ? "ГРАДИЕНТ ВДОЛЬ МАЗКА" : "ПРЕДПРОСМОТР ПАЛИТРЫ",
                x,y-11,w,TerrainMorphScreen.ACCENT,0.90f);
        context.fill(x-1,y-1,x+w+1,y+143,TerrainMorphScreen.BORDER);
        context.fill(x,y,x+w,y+142,TerrainMorphScreen.PANEL_ALT);
        if(TerrainMorphScreen.SETTINGS.gradientStops.isEmpty()) {
            host.drawScaledReadableText(context,host.font().trimToWidth("Нет блоков. Открой градиент.",Math.max(30,w-10)),x+5,y+12,TerrainMorphScreen.WHITE,0.86f);
            return;
        }
        boolean gradientSweep=host.gradientTool() && TerrainMorphScreen.SETTINGS.gradientStops.size()==TerrainMorphScreen.SETTINGS.gradientWeights.size();
        if(gradientSweep) {
            host.drawFittedReadableText(context,"ПЕРЕХОД ВДОЛЬ МАЗКА",x+5,y+6,w-10,TerrainMorphScreen.ACCENT,0.83f);
            drawGradientMaterialRibbon(context,x+5,y+23,w-10,26);
            host.drawFittedReadableText(context,"НАЧАЛО",x+5,y+54,w/3,TerrainMorphScreen.MUTED,0.77f);
            host.drawFittedReadableText(context,"КОНЕЦ",x+w-47,y+54,42,TerrainMorphScreen.MUTED,0.77f);
            host.drawFittedReadableText(context,"МАТЕРИАЛЫ В ПОРЯДКЕ",x+5,y+68,w-10,TerrainMorphScreen.MUTED,0.79f);
            int shown=Math.min(8,TerrainMorphScreen.SETTINGS.gradientStops.size());
            for(int i=0;i<shown;i++) {
                int cellW=(w-12)/4;
                int xx=x+6+(i%4)*cellW,yy=y+83+(i/4)*28;
                int color=0xFF000000|host.actualColor(TerrainMorphScreen.SETTINGS.gradientStops.get(i));
                context.fill(xx,yy,xx+cellW-3,yy+14,color);
                host.drawFittedReadableText(context,(i+1)+" · "+TerrainMorphScreen.SETTINGS.gradientWeights.get(i)+"%",
                        xx,yy+15,cellW-4,TerrainMorphScreen.WHITE,0.65f);
            }
            if(TerrainMorphScreen.SETTINGS.gradientStops.size()>8)host.drawFittedReadableText(context,
                    "+ ещё "+(TerrainMorphScreen.SETTINGS.gradientStops.size()-8)+" в списке слева",
                    x+5,y+140,w-10,TerrainMorphScreen.MUTED,0.75f);
        } else {
            int cols=Math.max(8,w/10),rows=13;
            int cellW=Math.max(1,w/cols),cellH=10;
            int[] colors=host.patchColors(cols,rows);
            for(var run:patchRuns.resolve(colors,cols,rows)){
                int left=x+run.from()*cellW,top=y+4+run.row()*cellH;
                int right=run.to()==cols?x+w:x+run.to()*cellW;
                context.fill(left,top,right,top+cellH,run.color());
            }
        }
        
        
        if(host.height>485) {
            host.drawReadableText(context,host.font(),"3D: "+(TerrainMorphScreen.SETTINGS.worldPreviewMode.equals("off")?"выкл":
                    TerrainMorphScreen.SETTINGS.compareBefore?"оригинал":TerrainMorphScreen.SETTINGS.worldPreviewMode.equals("coverage")?"маска":"цвет")
                    +(StrokeGhostPreview.active()?" • контур мазка":" • "+BrushOverlayRenderer.predictedSurfaceCount()+" граней"),
                    x,y+326,TerrainMorphScreen.ACCENT);
            host.drawReadableText(context,host.font(),"Оценка • Природа / градиент",x,y+340,TerrainMorphScreen.MUTED);
            if(!host.paletteNotice.isBlank()) {
                String notice=host.paletteNotice;
                if(host.font().getWidth(notice)>w)
                    notice=host.font().trimToWidth(notice,Math.max(8,w-host.font().getWidth("…")))+"…";
                host.drawReadableText(context,host.font(),notice,x,y+354,TerrainMorphScreen.ACCENT);
            }
        }
        if(host.height>y+448 && !TerrainMorphScreen.SETTINGS.gradientStops.isEmpty()) {
            int graphTop=y+382;
            host.drawFittedReadableText(context,"РАСПРЕДЕЛЕНИЕ ВДОЛЬ МАЗКА",x,graphTop,w,TerrainMorphScreen.ACCENT,0.83f);
            drawGradientMaterialRibbon(context,x,graphTop+17,w,20);
            host.drawFittedReadableText(context,"0%",x,graphTop+43,w/3,TerrainMorphScreen.MUTED,0.80f);
            host.drawFittedReadableText(context,"50%",x+w/2-11,graphTop+43,w/3,TerrainMorphScreen.MUTED,0.80f);
            host.drawFittedReadableText(context,"100%",x+w-42,graphTop+43,42,TerrainMorphScreen.MUTED,0.80f);
        }
    }

    void drawHelpWheel(DrawContext context) {
        int x=host.hsvX(),y=host.hsvY(),size=host.hsvSize();
        int hue=TerrainMorphScreen.SETTINGS.wheelStage==0?TerrainMorphScreen.SETTINGS.helpHue:TerrainMorphScreen.SETTINGS.endHue;
        int sat=TerrainMorphScreen.SETTINGS.wheelStage==0?TerrainMorphScreen.SETTINGS.helpSat:TerrainMorphScreen.SETTINGS.endSat;
        int val=TerrainMorphScreen.SETTINGS.wheelStage==0?TerrainMorphScreen.SETTINGS.helpLight:TerrainMorphScreen.SETTINGS.endLight;
        // HSV value is linear in RGB at a fixed hue/saturation. A vertical
        // gradient is visually continuous and avoids ~1,000 GUI rectangles
        // per frame (reduced to roughly size/5 vertical strips).
        if (host.hsvCachedHue != hue || host.hsvCachedSize != size) {
            host.hsvColumnColors = new int[(size + 4) / 5];
            for(int col=0; col<size; col+=5) {
                int saturation = Math.clamp((int)Math.round(100d*col/Math.max(1,size-1)),0,100);
                host.hsvColumnColors[col/5] = 0xFF000000 | HsvColor.rgb(hue,saturation,100);
            }
            if(host.hsvCachedSize!=size){
            host.hueBarColors = new int[(size+1)/2];
            for(int col=0;col<size;col+=2) {
                host.hueBarColors[col/2] = 0xFF000000 | HsvColor.rgb((int)(360d*col/size),100,100);
            }
            }
            host.hsvCachedHue = hue;
            host.hsvCachedSize = size;
        }
        for (int col=0;col<size;col+=5)
            context.fillGradient(x+col,y,x+Math.min(size,col+5),y+size,
                    host.hsvColumnColors[col/5],0xFF000000);
        // Reference guides make SV coordinates readable without covering the colors.
        for(int division=1;division<4;division++) {
            int gx=x+size*division/4;
            int gy=y+size*division/4;
            context.fill(gx,y,gx+1,y+size,0x44FFFFFF);
            context.fill(x,gy,x+size,gy+1,0x44FFFFFF);
        }
        int markerX=x+Math.clamp((int)Math.round((size-1)*sat/100d),0,size-1);
        int markerY=y+Math.clamp((int)Math.round((size-1)*(100-val)/100d),0,size-1);
        // A dark outline and bright center stay visible on both light and dark HSV colors.
        context.fill(markerX-4,markerY-1,markerX+5,markerY+2,0xFF181818);
        context.fill(markerX-1,markerY-4,markerX+2,markerY+5,0xFF181818);
        context.fill(markerX-2,markerY,markerX+3,markerY+1,0xFFFFFFFF);
        context.fill(markerX,markerY-2,markerX+1,markerY+3,0xFFFFFFFF);
        for(int col=0;col<size;col+=2)
            context.fill(x+col,host.hueY(),x+Math.min(size,col+2),host.hueY()+9,host.hueBarColors[col/2]);
        int selection=x+(int)Math.round(size*hue/360d);
        context.fill(selection-1,host.hueY()-2,selection+2,host.hueY()+11,TerrainMorphScreen.WHITE);
        // Compact RGB and texture sliders; the palette preview now sits next to HSV.
        int rgb=host.chosenHelpRgb();
        for(int i=0;i<3;i++){
            int part=(rgb>>((2-i)*8))&255;
            int yy=HsvPanelLayout.rgbY(host.rgbY(),i);
            host.drawReadableText(context,host.font(),"RGB".charAt(i)+": "+part,x,yy,TerrainMorphScreen.WHITE);
            int track=yy+13,w=host.pw()-22;
            context.fill(x,track,x+w,track+4,TerrainMorphScreen.BORDER);
            context.fill(x,track,x+(int)Math.round(w*part/255d),track+4,TerrainMorphScreen.ACCENT);
        }
        for(int i=0;i<2;i++){
            int value=i==0?TerrainMorphScreen.SETTINGS.helpColorWeight:TerrainMorphScreen.SETTINGS.helpVariation;
            String control=i==0?"Приоритет цвета":"Пестрота текстуры";
            int yy=HsvPanelLayout.textureY(host.rgbY(),i);
            host.drawFittedReadableText(context,control+" · "+value+"%",
                    x,yy,Math.max(28,host.pw()-22),TerrainMorphScreen.WHITE,1.0f);
            context.fill(x,yy+13,x+host.pw()-22,yy+17,TerrainMorphScreen.BORDER);
            context.fill(x,yy+13,x+(int)Math.round((host.pw()-22)*value/100d),yy+17,TerrainMorphScreen.ACCENT);
        }
        drawHsvPalettePreview(context);
        host.drawFittedReadableText(context,"БЛОКИ · "+host.helpMatches.size(),
                x,HsvPanelLayout.matchesHeaderY(host.rgbY())+3,Math.max(20,host.pw()-106),TerrainMorphScreen.MUTED,0.87f);
        if(host.helpMatches.isEmpty())
            host.drawFittedReadableText(context,"Блоки не найдены",x,host.helpListTop()+7,host.pw()-22,TerrainMorphScreen.MUTED,0.89f);
        else if(host.helpVisibleRows()==0)
            host.drawFittedReadableText(context,"Увеличь высоту окна",x,host.helpListTop()+3,host.pw()-22,TerrainMorphScreen.MUTED,0.85f);
        if(host.maxHelpScroll()>0)
            host.drawFittedReadableText(context,"Колёсико: "+(host.helpScroll+1)+"–"
                    +Math.min(host.helpMatches.size(),host.helpScroll+host.helpVisibleRows())+" / "+host.helpMatches.size(),
                    x,Math.min(host.height-13,host.helpListTop()
                            +((host.helpVisibleRows()+host.helpColumns()-1)/host.helpColumns())*TerrainMorphScreen.HELP_ROW+2),host.pw()-22,TerrainMorphScreen.MUTED,0.82f);
    }

    void drawHsvPalettePreview(DrawContext context) {
        int size=host.hsvSize();
        int x=HsvPanelLayout.paletteX(host.hsvX(),size);
        int w=HsvPanelLayout.paletteWidth(host.pw(),size);
        int y=host.hsvY();
        if(w<20)return;
        host.drawFittedReadableText(context,"ПРЕДПРОСМОТР",x,
                HsvPanelLayout.paletteTitleY(y),w,TerrainMorphScreen.MUTED,0.80f);
        int previewY=HsvPanelLayout.palettePatchY(y);
        int previewHeight=HsvPanelLayout.palettePatchHeight(size);
        context.fill(x,previewY,x+w,previewY+previewHeight,EditorPalette.RAISED);
        if(host.helpMatches.isEmpty()) {
            host.drawFittedReadableText(context,"НЕТ РЕКОМЕНДАЦИЙ",x,previewY+previewHeight/2-4,w,TerrainMorphScreen.MUTED,0.72f);
            return;
        }
        // Right-side preview is a pixel graph built from HSV recommendations,
        // not from the current gradient selection.
        int pixel = 3;
        int columns = Math.max(6, w / pixel);
        int rows = Math.max(6, previewHeight / pixel);
        int[] colors = host.recommendedPreviewColors(columns, rows);
        for(var run:hsvRuns.resolve(colors,columns,rows)){
            int left=x+run.from()*w/columns,right=x+run.to()*w/columns;
            int top=previewY+run.row()*previewHeight/rows,bottom=previewY+(run.row()+1)*previewHeight/rows;
            context.fill(left,top,right,bottom,run.color());
        }
        drawRecommendedMaterialRibbon(context,x,HsvPanelLayout.paletteRibbonY(y,size),w,7);
        host.drawFittedReadableText(context,"РЕКОМЕНДОВАНО · "+host.helpMatches.size(),
                x,HsvPanelLayout.paletteRibbonY(y,size)+10,w,TerrainMorphScreen.MUTED,0.74f);
    }

    void drawGradientTransitionPreview(DrawContext context,int x,int y,int width,int barHeight) {
        if(width<=0 || barHeight<=0)return;
        context.fill(x,y,x+width,y+barHeight,EditorPalette.RAISED);
        if(TerrainMorphScreen.SETTINGS.gradientStops.isEmpty() || TerrainMorphScreen.SETTINGS.gradientWeights.size()!=TerrainMorphScreen.SETTINGS.gradientStops.size())return;
        var raster=host.gradientRaster.transition(TerrainMorphScreen.SETTINGS.gradientStops,TerrainMorphScreen.SETTINGS.gradientWeights,TerrainMorphScreen.SETTINGS.gradientSoftness,
                TexturePaletteAnalyzer.revision(),width,barHeight,host::actualColor);
        for(var run:raster.runs()){
            int left=x+run.from()*width/raster.columns(),right=x+run.to()*width/raster.columns();
            int top=y+run.row()*barHeight/raster.rows(),bottom=y+(run.row()+1)*barHeight/raster.rows();
            if(right>left&&bottom>top)context.fill(left,top,right,bottom,run.color());
        }
    }

    private java.util.List<String> wrapTip(String content,int widthLimit) {
        java.util.List<String> lines=new java.util.ArrayList<>();
        for(String segment:content.split("\\n")) {
            StringBuilder line=new StringBuilder();
            for(String word:segment.split(" ")) {
                String candidate=line.isEmpty()?word:line+" "+word;
                if(!line.isEmpty()&&host.font().getWidth(EditorFont.body(candidate))>widthLimit-18) {
                    lines.add(line.toString());line.setLength(0);
                }
                if(!line.isEmpty())line.append(' ');
                line.append(word);
            }
            if(!line.isEmpty())lines.add(line.toString());
        }
        return lines;
    }

    private HelpTip pendingTip;
    private long hoverStart;
    private java.util.List<String> wrappedTip;
    private int wrapWidth;

    private HelpTip tipAt(int mouseX,int mouseY) {
        if(mouseX>=host.toolX()+2 && mouseX<host.toolX()+host.toolW()-12 && mouseY>=host.historyTop()+30
                && mouseY<host.historyTop()+30+host.historyRows()*14 && host.picker.mode==null && !host.manualOpen){
            int row=(mouseY-(host.historyTop()+30))/14;
            int idx=TerrainMorphScreen.OPERATIONS.size()-1-host.operationScroll-row;
            if(row>=0 && row<host.historyRows() && idx>=0 && idx<TerrainMorphScreen.OPERATIONS.size()){
                OperationTimeline.Action op=TerrainMorphScreen.OPERATIONS.get(idx);
                String title=switch(op.abbreviation()){
                    case "КСТ"->"Обычная кисть";case "ГРД"->"Градиентная кисть";
                    case "ПРР"->"Природа";case "ТОН"->"Тон";case "СГЛ"->"Сглаживание";
                    default->"Цветовая коррекция";};
                String label=title+" · "+op.changedBlocks()+" блоков";
                return new HelpTip(host.toolX(),host.historyTop()+30+row*14,host.toolW(),14,label);
            }
        }
        for(HelpTip tip:host.helpTips)
            if(mouseX>=tip.x() && mouseX<tip.x()+tip.w() && mouseY>=tip.y() && mouseY<tip.y()+tip.h())return tip;
        return null;
    }

    void renderEditorTip(DrawContext context,int mx,int my) {
        HelpTip hovered=TerrainMorphScreen.SETTINGS.hoverTips && !host.anyModalOpen()
                && !host.cameraController.dragging() && !TerrainMorphClient.paintingNow()
                && host.mc()!=null && host.mc().isWindowFocused()
                && GLFW.glfwGetMouseButton(host.mc().getWindow().getHandle(),0)!=GLFW.GLFW_PRESS
                ? tipAt(mx,my) : null;
        if(!java.util.Objects.equals(pendingTip,hovered)){
            pendingTip=hovered;
            wrappedTip=null;
            hoverStart=System.nanoTime();
        }
        if(hovered==null || System.nanoTime()-hoverStart<1_500_000_000L)return;
        int widthLimit=Math.min(340,Math.max(60,host.width-22));
        if(wrappedTip==null || widthLimit!=wrapWidth) {
            wrapWidth=widthLimit;
            wrappedTip=wrapTip(hovered.description(),widthLimit);
        }
        var lines=wrappedTip;
        int widest=0;
        for(String line:lines)widest=Math.max(widest,host.font().getWidth(EditorFont.body(line)));
        widthLimit=Math.min(widthLimit,widest+18);
        if(lines.isEmpty())return;
        int visible=Math.min(lines.size(),Math.max(1,(host.height-22)/12));
        int boxH=visible*12+14;
        int x=Math.clamp(mx+13+widthLimit>host.width-5?mx-widthLimit-13:mx+13,5,Math.max(5,host.width-widthLimit-5));
        int y=Math.clamp(my+15+boxH>host.height-5?my-boxH-10:my+15,5,Math.max(5,host.height-boxH-5));
        context.fill(x,y,x+widthLimit,y+boxH,TerrainMorphScreen.PANEL);
        context.fill(x,y,x+widthLimit,y+1,TerrainMorphScreen.ACCENT);
        context.fill(x,y,x+1,y+boxH,TerrainMorphScreen.BORDER);
        context.fill(x+widthLimit-1,y,x+widthLimit,y+boxH,TerrainMorphScreen.BORDER);
        for(int i=0;i<visible;i++) {
            String line=lines.get(i).replace("§7", "");
            if(host.font().getWidth(EditorFont.body(line))>widthLimit-16)
                line=host.font().trimToWidth(line,widthLimit-23)+"…";
            host.drawReadableText(context, host.font(),Text.literal(line),x+8,y+7+i*12,TerrainMorphScreen.WHITE);
        }
    }

    void drawEnvironmentDialog(DrawContext context) {
        NatureEnvironmentDialog.draw(context, host.font(), host.width, host.height,
                TerrainMorphScreen.SETTINGS.natureEnvironment, TerrainMorphScreen.SETTINGS.natureGeology, TerrainMorphScreen.WHITE, TerrainMorphScreen.ACCENT, TerrainMorphScreen.MUTED);
    }

    void drawRecommendedMaterialRibbon(DrawContext context,int x,int y,int width,int barHeight) {
        if(width<=0 || barHeight<=0)return;
        if(host.helpMatches.isEmpty()) {
            context.fill(x,y,x+width,y+barHeight,EditorPalette.RAISED);
            return;
        }
        int[] colors=new int[host.helpMatches.size()];
        for(int i=0;i<colors.length;i++)colors[i]=0xFF000000|host.actualColor(host.helpMatches.get(i).id());
        for(int px=0;px<width;px+=2) {
            double t=(px+0.5)/(double)width;
            int index=Math.min(colors.length-1, Math.max(0,(int)Math.floor(t*colors.length)));
            context.fill(x+px,y,x+Math.min(width,px+2),y+barHeight,colors[index]);
        }
        for(int q=0;q<=4;q++) {
            int xx=x+(int)Math.round(q*width/4.0);
            context.fill(xx,y-1,xx+1,y+barHeight+1,0x88ACD4CF);
        }
    }

    void drawGradientMaterialRibbon(DrawContext context,int x,int y,int width,int barHeight) {
        if(width<=0 || barHeight<=0)return;
        if(TerrainMorphScreen.SETTINGS.gradientStops.isEmpty() || TerrainMorphScreen.SETTINGS.gradientStops.size()!=TerrainMorphScreen.SETTINGS.gradientWeights.size()) {
            context.fill(x,y,x+width,y+barHeight,EditorPalette.RAISED);
            return;
        }
        var raster=host.gradientRaster.ribbon(TerrainMorphScreen.SETTINGS.gradientStops,TerrainMorphScreen.SETTINGS.gradientWeights,TerrainMorphScreen.SETTINGS.gradientSoftness,
                TexturePaletteAnalyzer.revision(),width,host::actualColor);
        for(var run:raster.runs())context.fill(x+run.from()*2,y,x+Math.min(width,run.to()*2),y+barHeight,run.color());
        for(int q=0;q<=4;q++) {
            int xx=x+(int)Math.round(q*width/4.0);
            context.fill(xx,y-1,xx+1,y+barHeight+1,0x88ACD4CF);
        }
    }

    void renderInlineGradient(DrawContext context) {
        if(!host.gradientTool())return;
        host.clampGradientListScroll();
        int x=host.gradientInnerX(),w=host.gradientInnerWidth(),head=host.gradientPanelY();
        context.fill(x,head-3,x+w,head-2,TerrainMorphScreen.BORDER);
        host.drawFittedReadableText(context,"ГРАДИЕНТ · "+TerrainMorphScreen.SETTINGS.gradientStops.size(),
                x,head,w-22,TerrainMorphScreen.ACCENT,0.82f);
        // A single left-to-right transition across the complete ordered gradient.
        drawGradientTransitionPreview(context,x,head+36,w,10);
        int top=host.gradientRowsY(),bottom=host.gradientRowsBottom();
        if(bottom<=top)return;
        context.fill(x,top-1,x+w,top,TerrainMorphScreen.BOOK_GOLD);
        if(!host.gradientAdvancedOpen && TerrainMorphScreen.SETTINGS.gradientStops.isEmpty()) {
            drawWrappedPanelText(context,"Палитра пуста. Нажми «+ Блок».",
                    x+2,top+7,w-6,Math.min(bottom,top+51),TerrainMorphScreen.MUTED);
        }
        int count=host.gradientEntryCount();
        for(int row=0;row<host.gradientVisibleRows();row++) {
            int index=host.gradientListScroll+row;
            if(index>=count)break;
            int y=host.gradientListRowY(index);
            if(y+TerrainMorphScreen.GRADIENT_INLINE_ROW>bottom)break;
            context.fill(x,y,x+w-4,y+TerrainMorphScreen.GRADIENT_INLINE_ROW-2,(row&1)==0?TerrainMorphScreen.PANEL_ALT:TerrainMorphScreen.PANEL);
            if(host.gradientAdvancedOpen)continue;
            String id=TerrainMorphScreen.SETTINGS.gradientStops.get(index);
            Identifier blockId=Identifier.tryParse(id);
            if(blockId!=null && Registries.BLOCK.containsId(blockId))context.drawItem(host.itemIcon(id),x+1,y+2);
            int percent=index<TerrainMorphScreen.SETTINGS.gradientWeights.size()?TerrainMorphScreen.SETTINGS.gradientWeights.get(index):0;
            int controlsX=GradientPanelLayout.controlsX(x,w);
            // Native 1:1 text: never shrink a wide block name into blurry 0.6x glyphs.
            host.drawFittedReadableText(context,blockLabel(id),x+20,y+5,
                    Math.max(12,controlsX-x-23),TerrainMorphScreen.WHITE,1.0f);
            int barX=GradientPanelLayout.barX(host.toolX());
            int barW=GradientPanelLayout.barWidth(host.toolW());
            int barY=y+GradientPanelLayout.BAR_OFFSET_Y;
            context.fill(barX,barY,barX+barW,barY+3,EditorPalette.RAISED);
            context.fill(barX,barY,barX+(int)Math.round(barW*percent/100.0),barY+3,TerrainMorphScreen.ACCENT);
            host.drawReadableText(context,host.font(),percent+"%",barX+barW+4,y+GradientPanelLayout.PERCENT_OFFSET_Y,TerrainMorphScreen.MUTED);
        }
        if(count>host.gradientVisibleRows()) {
            int trackX=x+w-3,trackY=top+2,trackH=Math.max(10,bottom-top-5);
            int thumbH=Math.max(12,(int)Math.round(trackH*(host.gradientVisibleRows()/(double)count)));
            int thumbY=trackY+(int)Math.round((trackH-thumbH)*host.gradientListScroll/(double)host.maxGradientListScroll());
            context.fill(trackX,trackY,trackX+3,trackY+trackH,EditorPalette.BORDER);
            context.fill(trackX,thumbY,trackX+3,thumbY+thumbH,TerrainMorphScreen.ACCENT);
        }
    }

    void renderGradientPopupForeground(DrawContext context,int mouseX,int mouseY,float delta) {
        if (!host.gradientEditorOpen) return;
        drawBookFrame(context,host.gradientPopupX()-4,5,host.gradientPopupWidth()+8,host.height-9,true);
        int px=host.gradientPopupX(),panelW=host.gradientPopupWidth();
        if (host.gradientEditorOpen) {
        px=host.gradientPopupX();panelW=host.gradientPopupWidth();
        host.drawReadableText(context,host.font(),"ГРАДИЕНТ · "+host.activeStopCount()+"/"+TerrainMorphScreen.SETTINGS.gradientStops.size(),
                px+7,103,TerrainMorphScreen.ACCENT);
        List<Integer> visible=host.visibleStops();
        for(int i=0;i<host.visibleStopRows();i++) {
            int at=host.stopScroll+i;
            if(at>=visible.size())break;
            int index=visible.get(at);
            String id=TerrainMorphScreen.SETTINGS.gradientStops.get(index);
            Identifier parsed=Identifier.tryParse(id);
            int sy=host.stopListY()+i*TerrainMorphScreen.STOP_ROW;
            if(host.multiSelectedStops.contains(id))context.fill(px+3,sy,px+6,sy+23,TerrainMorphScreen.ACCENT);
            if(host.stopReorderFrom==index || host.stopReorderTo==index)context.fill(px+5,sy+18,px+panelW-15,sy+20,TerrainMorphScreen.ACCENT);
            if(parsed!=null && Registries.BLOCK.containsId(parsed))
                context.drawItem(host.itemIcon(parsed.toString()),px+7,sy+2);
            int percent=index<TerrainMorphScreen.SETTINGS.gradientWeights.size()?TerrainMorphScreen.SETTINGS.gradientWeights.get(index):0;
            host.drawReadableText(context, host.font(),Text.literal(percent+"%"),px+panelW-29,sy+4,
                    host.gradientEnabled(id)?TerrainMorphScreen.ACCENT:EditorPalette.WARNING);
            int barLeft=px+25,barRight=px+panelW-72,barY=sy+23;
            context.fill(barLeft,barY,barRight,barY+4,EditorPalette.RAISED);
            int fill=barLeft+(int)Math.round((barRight-barLeft)*percent/100.0);
            context.fill(barLeft,barY,fill,barY+4,host.gradientEnabled(id)?EditorPalette.ACCENT:EditorPalette.ACCENT_DEEP);
        }
        context.fill(px+panelW-10,host.stopTrackY,px+panelW-5,host.stopTrackY+host.stopTrackH,EditorPalette.RAISED);
        int scrollMax=host.maxStopScroll();
        int thumb=Math.max(15,(int)Math.round(host.stopTrackH*(host.visibleStopRows()/(double)Math.max(host.visibleStopRows(),visible.size()))));
        int thumbTop=host.stopTrackY+(scrollMax==0?0:(int)Math.round((host.stopTrackH-thumb)*host.stopScroll/(double)scrollMax));
        context.fill(px+panelW-10,thumbTop,px+panelW-5,thumbTop+thumb,EditorPalette.ACCENT);
        int softnessY = host.gradientSoftnessY();
        host.drawReadableText(context, host.font(), "Плавность", px+10, softnessY, TerrainMorphScreen.WHITE);
        String value = TerrainMorphScreen.SETTINGS.gradientSoftness+"%";
        host.drawReadableText(context, host.font(), value, px+panelW-10-host.font().getWidth(value), softnessY, TerrainMorphScreen.ACCENT);
        int softBarLeft=px+10,softBarRight=px+panelW-10,softBarY=softnessY+13;
        context.fill(softBarLeft,softBarY,softBarRight,softBarY+4,EditorPalette.RAISED);
        int softKnob=softBarLeft+(int)Math.round(TerrainMorphScreen.SETTINGS.gradientSoftness/100.0*(softBarRight-softBarLeft));
        context.fill(softBarLeft,softBarY,softKnob,softBarY+4,EditorPalette.ACCENT);
        context.fill(softKnob-2,softBarY-2,softKnob+2,softBarY+6,TerrainMorphScreen.ACCENT);
        int stripeY=host.gradientPreviewY();
        if(stripeY+17<host.height-7 && !TerrainMorphScreen.SETTINGS.gradientStops.isEmpty()) {
            List<String> active = new ArrayList<>();
            List<Integer> weights = new ArrayList<>();
            for(int i=0;i<TerrainMorphScreen.SETTINGS.gradientStops.size() && i<TerrainMorphScreen.SETTINGS.gradientWeights.size();i++) {
                if(host.gradientEnabled(TerrainMorphScreen.SETTINGS.gradientStops.get(i))) {
                    active.add(TerrainMorphScreen.SETTINGS.gradientStops.get(i));weights.add(TerrainMorphScreen.SETTINGS.gradientWeights.get(i));
                }
            }
            if(!active.isEmpty()) {
                int trackLeft=px+7,trackWidth=panelW-14;
                List<Integer> normalized=GradientWeights.normalize(active,weights);
                
                int cursor=trackLeft,cumulative=0;
                for(int i=0;i<active.size();i++) {
                    cumulative += normalized.get(i);
                    int next=i==active.size()-1?trackLeft+trackWidth
                            :trackLeft+(int)Math.round(trackWidth*cumulative/100.0);
                    context.fill(cursor,stripeY,next,stripeY+6,0xFF000000|host.actualColor(active.get(i)));
                    cursor=next;
                }
                
                
                if(active.size()>1) {
                    int[] ideal=host.idealPreview(host.actualColor(active.get(0)),host.actualColor(active.get(active.size()-1)),trackWidth);
                    for(int step=0;step<ideal.length;step++)
                        context.fill(trackLeft+step,stripeY+9,trackLeft+step+1,stripeY+14,0xFF000000|ideal[step]);
                }
                
                int available=Math.max(0,host.height-stripeY-30);
                int gridRows=Math.min(8,available/9);
                if(gridRows>=2){
                    int gridCols=Math.max(14,Math.min(28,trackWidth/8));
                    int cell=Math.max(1,trackWidth/gridCols);
                    context.fill(trackLeft-1,stripeY+17,trackLeft+trackWidth+1,
                            stripeY+19+gridRows*9,TerrainMorphScreen.BOOK_GOLD);
                    ru.gravityforest.terrainmorph.core.PalettePatchPreview.Prepared distribution =
                            ru.gravityforest.terrainmorph.core.PalettePatchPreview.prepare(
                                    normalized, Math.max(4,TerrainMorphScreen.SETTINGS.previewPatchSize),TerrainMorphScreen.SETTINGS.natureSeed,TerrainMorphScreen.SETTINGS.previewTerrain);
                    int[] materialColors = new int[active.size()];
                    for (int i = 0; i < active.size(); i++) materialColors[i] =
                            0xFF000000 | host.actualColor(active.get(i));
                    for(int r=0;r<gridRows;r++)for(int c=0;c<gridCols;c++){
                        int pick=distribution.pick(c,r);
                        if(pick<0||pick>=active.size())continue;
                        int ax=trackLeft+c*cell;
                        context.fill(ax,stripeY+19+r*9,
                                c==gridCols-1?trackLeft+trackWidth:ax+cell,
                                stripeY+28+r*9,materialColors[pick]);
                    }
                    if(stripeY+30+gridRows*9<host.height-5)
                        host.drawReadableText(context,host.font(),"МАТЕРИАЛЫ · ПЯТНА",trackLeft,stripeY+21+gridRows*9,TerrainMorphScreen.MUTED);
                }
            }
        }
        }
        if (host.optionMenuKind==null && host.picker.mode==null) {
            for (ButtonWidget button : host.gradientModalButtons)
                if (button.visible) button.render(context,mouseX,mouseY,delta);
            if (host.presetName!=null && host.presetName.visible) host.presetName.render(context,mouseX,mouseY,delta);
            drawCompactLabels(context);
        }
    }

    void drawToolListHeading(DrawContext context,String title,int x,int y,int availableWidth) {
        int textWidth=host.font().getWidth(EditorFont.body(title));
        if(textWidth<=availableWidth) {
            host.drawReadableText(context,host.font(),title,x,y,TerrainMorphScreen.WHITE);
            return;
        }
        // Only compress this heading horizontally when the GUI font requires it.
        // Its height remains the native pixel-aligned Minecraft font height.
        float scaleX=availableWidth/(float)Math.max(1,textWidth);
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x,y);
        context.getMatrices().scale(scaleX,1.0f);
        context.drawText(host.font(),EditorFont.body(title),0,0,TerrainMorphScreen.WHITE,false);
        context.getMatrices().popMatrix();
    }

    int drawWrappedPanelText(DrawContext context,String content,int x,int y,
                                     int availableWidth,int bottom,int color) {
        StringBuilder line=new StringBuilder();
        for(String word:content.strip().split("\\s+")) {
            if(word.isEmpty())continue;
            String candidate=line.isEmpty()?word:line+" "+word;
            if(!line.isEmpty()&&host.font().getWidth(EditorFont.body(candidate))>availableWidth) {
                if(y+9>bottom)return y;
                host.drawFittedReadableText(context,line.toString(),x,y,availableWidth,color,1.0f);
                y+=12;
                line.setLength(0);
            }
            if(!line.isEmpty())line.append(' ');
            line.append(word);
        }
        if(!line.isEmpty()&&y+9<=bottom) {
            host.drawFittedReadableText(context,line.toString(),x,y,availableWidth,color,1.0f);
            y+=12;
        }
        return y;
    }

    void drawCompactLabels(DrawContext context) {
        EditorChromeRenderer.drawCompactLabels(context, host.font(), host.compactLabels,
                host.width, host.height, host.rx(), host.pw(), TerrainMorphScreen.CHROME_THEME);
    }

    void drawTabGlyphs(DrawContext context) {
        EditorChromeRenderer.drawTabGlyphs(context, host.tabGlyphs, TerrainMorphScreen.SETTINGS.rightPanel,
                TerrainMorphScreen.CHROME_THEME);
    }

    void drawToolGlyphs(DrawContext context) {
        EditorChromeRenderer.drawToolGlyphs(context, host.toolGlyphs, TerrainMorphScreen.SETTINGS.tool,
                TerrainMorphScreen.SETTINGS.sourceMask, TerrainMorphScreen.SETTINGS.targetMask, TerrainMorphScreen.CHROME_THEME);
    }

    void drawVerticalTools(DrawContext context) {
        EditorChromeRenderer.drawVerticalTools(context, host.font(), TerrainMorphScreen.ALL_TOOL_GROUPS,
                TerrainMorphScreen.ALL_TOOL_TITLES, host.listX(), host.listW(), host.height, host.toolListScroll,
                TerrainMorphScreen.TOOL_GROUP_HEADER, TerrainMorphScreen.TOOL_ICON_COLUMNS, TerrainMorphScreen.TOOL_ICON_STEP, TerrainMorphScreen.CHROME_THEME);
    }

    void drawCategoryIcons(DrawContext context) { }

}
