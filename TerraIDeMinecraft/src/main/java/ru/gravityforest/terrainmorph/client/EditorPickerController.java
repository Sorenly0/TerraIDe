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


/** Handles block picker selection, category changes and scrolling. */
final class EditorPickerController {
    private final TerrainMorphScreen host;
    EditorPickerController(TerrainMorphScreen host){this.host=host;}
    void openMaskDialog(String chosenMode) {
        TerrainMorphClient.cancelPaint();host.cameraController.release(host.mc());
        host.picker.open(chosenMode);
        host.hsvEyedropperActive=false;
        host.picker.catalog.clear();
        host.maskSearch=new TextFieldWidget(host.font(),host.maskModalX()+12,host.maskModalY()+41,host.maskModalW()-24,22,Text.literal("Поиск блока"));
        host.maskSearch.setMaxLength(65);
        host.maskSearch.setChangedListener(value->host.picker.resetScroll());
        host.addEditorWidget(host.maskSearch);
        host.setFocused(host.maskSearch);
        host.lockBackgroundWidgets();
    }

    void closeMaskDialog() {
        host.picker.close();host.maskSearch=null;host.refresh();
    }

    void applyMaskGroup(boolean add) {
        if(!host.maskGroupMode() || "all".equals(host.picker.category)) {
            host.picker.notice="Выбери конкретную категорию";return;
        }
        boolean sourceSide="source".equals(host.picker.mode);
        Set<String> chosen=sourceSide?TerrainMorphScreen.SETTINGS.sourceBlocks:TerrainMorphScreen.SETTINGS.targetBlocks;
        List<String> ids=host.picker.catalog.group(host.picker.category,TerrainMorphScreen.SETTINGS.showGlazed);
        int changed=0;
        for(String id:ids) {
            if(add) {
                if(!chosen.contains(id) && chosen.size()<128){chosen.add(id);changed++;}
            } else if(chosen.remove(id))changed++;
        }
        if(add){if(sourceSide)TerrainMorphScreen.SETTINGS.sourceMask=PaintMask.CUSTOM;else TerrainMorphScreen.SETTINGS.targetMask=PaintMask.CUSTOM;}
        if(changed>0)TerrainMorphScreen.SETTINGS.send("terrainfx "+(sourceSide?"source":"target")+"-group "+(add?"add ":"remove ")+host.picker.category);
        if(add)TerrainMorphScreen.SETTINGS.send("terrainfx "+(sourceSide?"source":"target")+"-mask custom");
        // An empty custom destination set blocks every tool, often invisibly.
        if (!sourceSide && PaintMask.CUSTOM.equals(TerrainMorphScreen.SETTINGS.targetMask) && chosen.isEmpty()) {
            TerrainMorphScreen.SETTINGS.targetMask=PaintMask.ALL;
            TerrainMorphScreen.SETTINGS.send("terrainfx target-mask all");
        }
        host.picker.notice=(add?"Добавлено: ":"Убрано: ")+changed+(chosen.size()>=128?" · предел 128":"");
        if (sourceSide) TerrainMorphScreen.savePreferences(); else TerrainMorphScreen.SETTINGS.saveToolMaterials();
    }

    void dragMaskScroll(double mouseY) {
        var bar=host.maskScrollMetrics();
        host.picker.scroll=bar.scrollAt(mouseY-host.maskTrackY()-host.picker.grab);
    }

    boolean clickMaskDialog(Click click) {
        if(click.button()!=GLFW.GLFW_MOUSE_BUTTON_LEFT)return true;
        double mx=click.x(),my=click.y();
        int x=host.maskModalX(),y=host.maskModalY(),w=host.maskModalW(),h=host.maskModalH();
        if(!host.modalHit(mx,my,x,y,w,h)||host.modalHit(mx,my,x+w-35,y+8,25,24)){
            closeMaskDialog();return true;
        }
        if(host.maskSearch!=null && host.modalHit(mx,my,x+12,y+41,w-24,22)) {
            host.setFocused(host.maskSearch);
            host.maskSearch.setFocused(true);
            return host.maskSearch.mouseClicked(click,false);
        }
        if("paint".equals(host.picker.mode) && host.modalHit(mx,my,x+w-161,y+h-32,149,23)) {
            TerrainMorphScreen.RECENT_BLOCKS.clear();TerrainMorphScreen.recentPage=0;TerrainMorphScreen.savePreferences();return true;
        }
        boolean selectingPaint="paint".equals(host.picker.mode)||"gradient".equals(host.picker.mode);
        boolean sourceSide="source".equals(host.picker.mode);
        Set<String> chosen=sourceSide?TerrainMorphScreen.SETTINGS.sourceBlocks:TerrainMorphScreen.SETTINGS.targetBlocks;
        String prefix=sourceSide?"source":"target";
        if(sourceSide) {
            int half=(w-28)/2;
            if(host.modalHit(mx,my,x+12,y+71,half,22)) {TerrainMorphScreen.setSourceMode(SourceBlockMask.ONLY);return true;}
            if(host.modalHit(mx,my,x+16+half,y+71,half,22)) {TerrainMorphScreen.setSourceMode(SourceBlockMask.EXCLUDE);return true;}
            if(host.modalHit(mx,my,x+12,y+101,w-24,22)) {TerrainMorphScreen.clearSourceBlocks();return true;}
        }
        if(host.maskGroupMode()) {
            if(host.modalHit(mx,my,x+12,y+101,27,22)
                    || host.modalHit(mx,my,x+w-39,y+101,27,22)) {
                int step=mx<x+w/2?-1:1;
                int index=Math.floorMod(MaskBlockCategories.index(host.picker.category)+step,
                        MaskBlockCategories.IDS.length);
                host.picker.category=MaskBlockCategories.IDS[index];
                host.picker.scroll=0;host.picker.grab=-1;host.picker.notice="";
                return true;
            }
            int groupW=(w-28)/2;
            if(host.modalHit(mx,my,x+12,y+128,groupW,22)){applyMaskGroup(true);return true;}
            if(host.modalHit(mx,my,x+16+groupW,y+128,groupW,22)){applyMaskGroup(false);return true;}
        }
        var bar=host.maskScrollMetrics();
        if(host.modalHit(mx,my,host.maskTrackX()-2,host.maskTrackY(),12,bar.trackHeight())) {
            if(bar.maxScroll()>0) {
                int local=(int)(my-host.maskTrackY());
                host.picker.grab=local>=bar.thumbTop() && local<bar.thumbTop()+bar.thumbHeight()
                        ? local-bar.thumbTop():bar.thumbHeight()/2;
                dragMaskScroll(my);
            }
            return true;
        }
        host.picker.scroll=Math.clamp(host.picker.scroll,0,bar.maxScroll());
        if(selectingPaint){
            int cols=host.maskColumns(),cellW=host.maskCellWidth();
            List<String> entries=host.maskBlockEntries();
            int first=host.picker.scroll*cols;
            for(int index=first;index<Math.min(entries.size(),first+host.maskRows()*cols);index++) {
                int local=index-first,cx=x+12+(local%cols)*cellW,cy=y+host.maskListTop()+(local/cols)*49;
                if(host.modalHit(mx,my,cx,cy,cellW-4,46)) {
                    if("gradient".equals(host.picker.mode)) host.addGradientStop(entries.get(index));
                    else {TerrainMorphScreen.SETTINGS.paintBlock=entries.get(index);TerrainMorphScreen.rememberPaintBlock(TerrainMorphScreen.SETTINGS.paintBlock);
                        TerrainMorphScreen.SETTINGS.send("terrainfx paint-block "+TerrainMorphScreen.SETTINGS.paintBlock);TerrainMorphScreen.savePreferences();}
                    closeMaskDialog();return true;
                }
            }
            return true;
        }
        int optionWidth=(w-34)/3;
        if(!sourceSide && host.modalHit(mx,my,x+12,y+71,optionWidth,22)) {
            
            TerrainMorphScreen.SETTINGS.targetMask=PaintMask.SAME;
            TerrainMorphScreen.SETTINGS.send("terrainfx target-mask same");
            TerrainMorphScreen.SETTINGS.saveToolMaterials();return true;
        }
        if(!sourceSide && host.modalHit(mx,my,x+16+optionWidth,y+71,optionWidth,22)) {
            TerrainMorphScreen.SETTINGS.targetMask=PaintMask.ALL;
            TerrainMorphScreen.SETTINGS.send("terrainfx target-mask all");
            TerrainMorphScreen.SETTINGS.saveToolMaterials();return true;
        }
        if(!sourceSide && host.modalHit(mx,my,x+20+optionWidth*2,y+71,optionWidth,22)) {
            chosen.clear();TerrainMorphScreen.SETTINGS.send("terrainfx "+prefix+"-block clear");
            if(!sourceSide) {
                // Clearing the list means unrestricted output, not a permanently
                // unpaintable empty custom material list.
                TerrainMorphScreen.SETTINGS.targetMask=PaintMask.ALL;
                TerrainMorphScreen.SETTINGS.send("terrainfx target-mask all");
                TerrainMorphScreen.SETTINGS.saveToolMaterials();
            } else TerrainMorphScreen.savePreferences();
            return true;
        }
        int cols=host.maskColumns(), cellW=host.maskCellWidth();
        List<String> entries=host.maskBlockEntries();
        int first=host.picker.scroll*cols;
        for(int index=first;index<Math.min(entries.size(),first+host.maskRows()*cols);index++) {
            int local=index-first,cx=x+12+(local%cols)*cellW,cy=y+host.maskListTop()+(local/cols)*49;
            if(!host.modalHit(mx,my,cx,cy,cellW-4,46))continue;
            String id=entries.get(index);
            if(chosen.contains(id)){chosen.remove(id);TerrainMorphScreen.SETTINGS.send("terrainfx "+prefix+"-block remove "+id);}
            else if(chosen.size()<128){chosen.add(id);TerrainMorphScreen.SETTINGS.send("terrainfx "+prefix+"-block add "+id);}
            if (!sourceSide) {
                TerrainMorphScreen.SETTINGS.targetMask=chosen.isEmpty()?PaintMask.ALL:PaintMask.CUSTOM;
                TerrainMorphScreen.SETTINGS.send("terrainfx target-mask " + TerrainMorphScreen.SETTINGS.targetMask);
                TerrainMorphScreen.SETTINGS.saveToolMaterials();
            } else TerrainMorphScreen.savePreferences();
            return true;
        }
        return true;
    }

}
