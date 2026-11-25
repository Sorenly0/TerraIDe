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


/** Handles color picker input and material recommendations. */
final class EditorHsvController {
    private final TerrainMorphScreen host;
    private record MatchKey(GradientCandidateCache.Key filter,int rgb,int variation,int weight,
                            String pinnedId,int pinnedRgb,int pinnedStage,int stage,int limit) {}
    private MatchKey lastKey;
    private Object lastWorld;
    private List<GradientHelp.Sample> preparedSource;
    private GradientHelp.Prepared prepared;
    void invalidate(){lastKey=null;lastWorld=null;preparedSource=null;prepared=null;}
    private GradientCandidateCache.Key candidateKey(){
        var s=TerrainMorphScreen.SETTINGS;
        return new GradientCandidateCache.Key(s.helpSearch,s.sourceMask,s.sourceBlocks,s.showGlazed,TexturePaletteAnalyzer.revision());
    }
    void refreshMatches(){
        var s=TerrainMorphScreen.SETTINGS;
        var key=new MatchKey(candidateKey(),chosenHelpRgb(),s.helpVariation,s.helpColorWeight,
                host.sampledHsvBlockId,host.sampledHsvRgb,host.sampledHsvStage,s.wheelStage,TerrainMorphScreen.HELP_RECOMMENDATIONS);
        Object world=MinecraftClient.getInstance().world;
        if(key.equals(lastKey)&&world==lastWorld)return;
        host.helpMatches=matchesFor(key.rgb(),key.limit());
        lastKey=key;lastWorld=world;
    }
    EditorHsvController(TerrainMorphScreen host){this.host=host;}
    boolean sampleHsvAt(double x,double y) {
        if(host.mc()==null || host.mc().world==null) {
            host.paletteNotice="Нет загруженного мира";return false;
        }
        BlockHitResult hit=TerrainMorphClient.pickAtCursor(host.mc(),x,y,TerrainMorphScreen.SETTINGS.reach);
        if(hit==null || !host.mc().world.isChunkLoaded(hit.getBlockPos())) {
            host.paletteNotice="Выбери видимую грань блока";return false;
        }
        net.minecraft.block.BlockState state=host.mc().world.getBlockState(hit.getBlockPos());
        String id=Registries.BLOCK.getId(state.getBlock()).toString();
        Integer rgb=TexturePaletteAnalyzer.color(id,hit.getSide());
        if(rgb==null)rgb=state.getMapColor(host.mc().world,hit.getBlockPos()).color&0xFFFFFF;
        if(rgb==null) {host.paletteNotice="Не удалось определить цвет блока";return false;}
        setPickedRgb(rgb);
        boolean eligible=MaskBlockCatalog.catalogEligible(state.getBlock(),TerrainMorphScreen.SETTINGS.showGlazed);
        host.sampledHsvBlockId=eligible ? id : "";
        host.sampledHsvRgb=chosenHelpRgb();
        host.sampledHsvStage=TerrainMorphScreen.SETTINGS.wheelStage;
        host.invalidateHelpMatches();
        host.helpScroll=0;
        host.paletteNotice=eligible
                ? "Пипетка: "+blockLabel(id)+" — первый в рекомендациях"
                : "Пипетка: взят цвет "+blockLabel(id)+" (неполный или служебный блок нельзя добавить в градиент)";
        host.hsvEyedropperActive=false;
        return true;
    }

    int chosenHelpRgb() {return TerrainMorphScreen.SETTINGS.wheelStage==0?TerrainMorphScreen.SETTINGS.helpRgb:TerrainMorphScreen.SETTINGS.endRgb;}

    int firstHelpRgb() {return TerrainMorphScreen.SETTINGS.helpRgb;}

    int secondHelpRgb() {return TerrainMorphScreen.SETTINGS.endRgb;}

    boolean helpCandidate(String id) {
        if(TerrainMorphScreen.SETTINGS.helpSearch.equals("all"))return true;
        if(TerrainMorphScreen.SETTINGS.helpSearch.equals("natural"))return
                GradientCategories.matches("stone",id) || GradientCategories.matches("soil",id)
                || GradientCategories.matches("sand",id) || GradientCategories.matches("mud",id)
                || GradientCategories.matches("moss",id) || GradientCategories.matches("leaves",id)
                || GradientCategories.matches("wood",id);
        // "Only current mask" refers to the source blocks users can edit.
        return SourceBlockMask.allows(TerrainMorphScreen.SETTINGS.sourceMask,TerrainMorphScreen.SETTINGS.sourceBlocks,id);
    }

    java.util.List<GradientHelp.Sample> eligibleGradientSamples(MinecraftClient current) {
        java.util.List<GradientHelp.Sample> candidates=new java.util.ArrayList<>();
        // Stable candidate colors are independent of the RGB cursor.
        for(Block block:Registries.BLOCK) {
            if(!MaskBlockCatalog.catalogEligible(block,TerrainMorphScreen.SETTINGS.showGlazed))continue;
            String id=Registries.BLOCK.getId(block).toString();
            if(!helpCandidate(id))continue;
            Integer colour=TexturePaletteAnalyzer.color(id);
            if(colour==null && current.world!=null)
                colour=block.getDefaultState().getMapColor(current.world,BlockPos.ORIGIN).color&0xFFFFFF;
            if(colour==null)continue;
            candidates.add(new GradientHelp.Sample(id,colour,TexturePaletteAnalyzer.variation(id)));
        }
        return candidates;
    }

    java.util.List<GradientHelp.Match> matchesFor(int rgb, int limit) {
        MinecraftClient current=MinecraftClient.getInstance();
        GradientCandidateCache.Key candidateKey = candidateKey();
        java.util.List<GradientHelp.Sample> candidates=host.gradientCandidateCache.resolve(
                candidateKey,current.world,()->eligibleGradientSamples(current));
        GradientHelp.Sample sampled=null;
        if(!host.sampledHsvBlockId.isBlank() && TerrainMorphScreen.SETTINGS.wheelStage==host.sampledHsvStage && rgb==host.sampledHsvRgb) {
            // The picked material is kept even if the current automatic category
            // (such as "natural") would normally filter it out.
            sampled=new GradientHelp.Sample(host.sampledHsvBlockId,host.sampledHsvRgb,
                    TexturePaletteAnalyzer.variation(host.sampledHsvBlockId));
        }
        if(preparedSource!=candidates){prepared=new GradientHelp.Prepared(candidates);preparedSource=candidates;}
        return prepared.rankWithPinned(rgb,TerrainMorphScreen.SETTINGS.helpVariation/100.0,
                TerrainMorphScreen.SETTINGS.helpColorWeight,sampled,limit);
    }

    void changeHelp(int which,int value) {
        value=Math.clamp(value,0,100);
        switch(which){
            case 0 -> TerrainMorphScreen.SETTINGS.helpColorWeight=value;
            case 1 -> {if(TerrainMorphScreen.SETTINGS.wheelStage==0)TerrainMorphScreen.SETTINGS.helpSat=value;else TerrainMorphScreen.SETTINGS.endSat=value;syncPickedRgbFromHsv();}
            case 2 -> {if(TerrainMorphScreen.SETTINGS.wheelStage==0)TerrainMorphScreen.SETTINGS.helpLight=value;else TerrainMorphScreen.SETTINGS.endLight=value;syncPickedRgbFromHsv();}
            case 3 -> TerrainMorphScreen.SETTINGS.helpVariation=value;
        }
    }

    void setPickedRgb(int rgb) {
        int exactRgb=rgb&0xFFFFFF;
        int[] hsv=HsvColor.hsv(exactRgb);
        if(TerrainMorphScreen.SETTINGS.wheelStage==0){TerrainMorphScreen.SETTINGS.helpRgb=exactRgb;TerrainMorphScreen.SETTINGS.helpHue=hsv[0];TerrainMorphScreen.SETTINGS.helpSat=hsv[1];TerrainMorphScreen.SETTINGS.helpLight=hsv[2];}
        else {TerrainMorphScreen.SETTINGS.endRgb=exactRgb;TerrainMorphScreen.SETTINGS.endHue=hsv[0];TerrainMorphScreen.SETTINGS.endSat=hsv[1];TerrainMorphScreen.SETTINGS.endLight=hsv[2];}
    }

    void syncPickedRgbFromHsv() {
        if(TerrainMorphScreen.SETTINGS.wheelStage==0)TerrainMorphScreen.SETTINGS.helpRgb=HsvColor.rgb(TerrainMorphScreen.SETTINGS.helpHue,TerrainMorphScreen.SETTINGS.helpSat,TerrainMorphScreen.SETTINGS.helpLight);
        else TerrainMorphScreen.SETTINGS.endRgb=HsvColor.rgb(TerrainMorphScreen.SETTINGS.endHue,TerrainMorphScreen.SETTINGS.endSat,TerrainMorphScreen.SETTINGS.endLight);
    }

    void setRgbChannel(int channel,double cursorX) {
        int value=Math.clamp((int)Math.round(255*(cursorX-host.hsvX())/Math.max(1,host.pw()-22)),0,255);
        // Other RGB channels must remain byte-for-byte unchanged.
        setPickedRgb(HsvColor.channel(chosenHelpRgb(),channel,value));
    }

    void updateHsvControl(int control,double mx,double my) {
        if(control>=0 && control<3){setRgbChannel(control,mx);return;}
        if(control==3){
            int h=Math.clamp((int)Math.round(359*(mx-host.hsvX())/Math.max(1,host.hsvSize()-1)),0,359);
            if(TerrainMorphScreen.SETTINGS.wheelStage==0)TerrainMorphScreen.SETTINGS.helpHue=h;else TerrainMorphScreen.SETTINGS.endHue=h;
        } else if(control==4){
            int s=Math.clamp((int)Math.round(100*(mx-host.hsvX())/Math.max(1,host.hsvSize()-1)),0,100);
            int v=Math.clamp((int)Math.round(100*(1-(my-host.hsvY())/(double)Math.max(1,host.hsvSize()-1))),0,100);
            if(TerrainMorphScreen.SETTINGS.wheelStage==0){TerrainMorphScreen.SETTINGS.helpSat=s;TerrainMorphScreen.SETTINGS.helpLight=v;}
            else {TerrainMorphScreen.SETTINGS.endSat=s;TerrainMorphScreen.SETTINGS.endLight=v;}
        } else if(control==5 || control==6){
            int value=Math.clamp((int)Math.round(100*(mx-host.hsvX())/Math.max(1,host.pw()-22)),0,100);
            if(control==5)TerrainMorphScreen.SETTINGS.helpColorWeight=value;else TerrainMorphScreen.SETTINGS.helpVariation=value;
        }
        // HSV is an intentional multi-channel edit; only RGB sliders preserve the other channels.
        if(control==3 || control==4)syncPickedRgbFromHsv();
    }

}
