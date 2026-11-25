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


/** Owns gradient editing operations and palette algorithms. */
final class EditorGradientController {
    private final TerrainMorphScreen host;
    EditorGradientController(TerrainMorphScreen host){this.host=host;}
    void rememberPalette() {
        host.paletteHistory.remember(TerrainMorphScreen.SETTINGS.gradientStops, TerrainMorphScreen.SETTINGS.gradientWeights, TerrainMorphScreen.SETTINGS.gradientCategory);
    }

    void undoPalette() {
        String restored = host.paletteHistory.undo(TerrainMorphScreen.SETTINGS.gradientStops, TerrainMorphScreen.SETTINGS.gradientWeights, TerrainMorphScreen.SETTINGS.gradientCategory);
        if (restored == null) {host.paletteNotice="Палитру пока нечего отменять";host.refresh();return;}
        TerrainMorphScreen.SETTINGS.gradientCategory=restored;
        host.activeStop=-1;host.stopScroll=0;
        updateGradient();
        host.paletteNotice="Отмена палитры (мир не изменён)";
    }

    void redoPalette() {
        String restored = host.paletteHistory.redo(TerrainMorphScreen.SETTINGS.gradientStops, TerrainMorphScreen.SETTINGS.gradientWeights, TerrainMorphScreen.SETTINGS.gradientCategory);
        if (restored == null) {host.paletteNotice="Нет отменённых действий";host.refresh();return;}
        TerrainMorphScreen.SETTINGS.gradientCategory=restored;
        host.activeStop=-1;host.stopScroll=0;
        updateGradient();
        host.paletteNotice="Палитра восстановлена";
    }

    int actualColor(String id) {
        Integer rgb=TexturePaletteAnalyzer.color(id);
        if(rgb!=null)return rgb;
        Identifier name=Identifier.tryParse(id);
        if(name!=null && Registries.BLOCK.containsId(name) && host.mc()!=null && host.mc().world!=null)
            return Registries.BLOCK.get(name).getDefaultState().getMapColor(host.mc().world,BlockPos.ORIGIN).color&0xFFFFFF;
        return 0x808080;
    }

    PerceptualPalette.Sample sample(String id) {
        return new PerceptualPalette.Sample(id,actualColor(id),TexturePaletteAnalyzer.variation(id));
    }

    List<PerceptualPalette.Sample> paletteSamples() {
        List<PerceptualPalette.Sample> found = new ArrayList<>();
        for (String id:TerrainMorphScreen.SETTINGS.gradientStops) found.add(sample(id));
        return found;
    }

    void smartSortPalette() {
        if(TerrainMorphScreen.SETTINGS.gradientStops.size()<4) {host.paletteNotice="Для сортировки нужно 4+ блока";host.refresh();return;}
        List<String> sorted=PerceptualPalette.smoothOrder(TerrainMorphScreen.SETTINGS.gradientStops,paletteSamples(),TerrainMorphScreen.SETTINGS.textureBias);
        if(sorted.equals(TerrainMorphScreen.SETTINGS.gradientStops)){host.paletteNotice="Порядок уже оптимален";host.refresh();return;}
        rememberPalette();
        List<String> before=new ArrayList<>(TerrainMorphScreen.SETTINGS.gradientStops);
        List<Integer> previous=new ArrayList<>(TerrainMorphScreen.SETTINGS.gradientWeights);
        TerrainMorphScreen.SETTINGS.gradientStops.clear();TerrainMorphScreen.SETTINGS.gradientStops.addAll(sorted);
        TerrainMorphScreen.SETTINGS.gradientWeights.clear();for(String id:sorted)TerrainMorphScreen.SETTINGS.gradientWeights.add(previous.get(before.indexOf(id)));
        host.paletteNotice="Переупорядочено по воспринимаемому цвету";
        updateGradient();
    }

    void equalPaletteWeights() {
        if(TerrainMorphScreen.SETTINGS.gradientStops.isEmpty())return;
        rememberPalette();
        TerrainMorphScreen.SETTINGS.gradientWeights.clear();
        for(String ignored:TerrainMorphScreen.SETTINGS.gradientStops)TerrainMorphScreen.SETTINGS.gradientWeights.add(1);
        normalizeWeights();host.paletteNotice="Доли выровнены до 100%";updateGradient();
    }

    void autoPaletteRamp() {
        if(TerrainMorphScreen.SETTINGS.gradientStops.size()<2){host.paletteNotice="Нужны хотя бы 2 крайних блока";host.refresh();return;}
        String first=TerrainMorphScreen.SETTINGS.gradientStops.get(0), last=TerrainMorphScreen.SETTINGS.gradientStops.get(TerrainMorphScreen.SETTINGS.gradientStops.size()-1);
        List<PerceptualPalette.Sample> choices=new ArrayList<>();
        for(Block candidate:Registries.BLOCK) {
            if(!MaskBlockCatalog.catalogEligible(candidate,TerrainMorphScreen.SETTINGS.showGlazed))continue;
            String id=Registries.BLOCK.getId(candidate).toString();
            if(!TerrainMorphScreen.previewTargetAllowed(first,id))continue;
            if(!TerrainMorphScreen.SETTINGS.showOtherCategories && !GradientCategories.matches(TerrainMorphScreen.SETTINGS.gradientCategory,id))continue;
            choices.add(sample(id));
        }
        List<String> suggested=PerceptualPalette.ramp(sample(first),sample(last),choices,TerrainMorphScreen.SETTINGS.rampSteps,TerrainMorphScreen.SETTINGS.rampSpace,TerrainMorphScreen.SETTINGS.textureBias);
        if(suggested.size()<3){host.paletteNotice="Недостаточно подходящих промежуточных блоков";host.refresh();return;}
        
        rememberPalette();TerrainMorphScreen.SETTINGS.gradientStops.clear();TerrainMorphScreen.SETTINGS.gradientStops.addAll(suggested);
        TerrainMorphScreen.SETTINGS.gradientWeights.clear();for(String ignored:suggested)TerrainMorphScreen.SETTINGS.gradientWeights.add(1);
        normalizeWeights();host.activeStop=-1;host.stopScroll=0;
        host.paletteNotice="Автопереход: "+suggested.size()+" целых блоков ("+TerrainMorphScreen.SETTINGS.rampSpace.toUpperCase(Locale.ROOT)+")";
        updateGradient();
    }

    void sampleWorldBlock() {
        if(host.mc()==null || host.mc().world==null || host.lastWorldX<0 || host.lastWorldY<0){
            host.paletteNotice="Сначала наведи мышь на блок в мире";host.refresh();return;
        }
        BlockHitResult hit=TerrainMorphClient.pickAtCursor(host.mc(),host.lastWorldX,host.lastWorldY,TerrainMorphScreen.SETTINGS.reach);
        if(hit==null){host.paletteNotice="Под курсором нет блока";host.refresh();return;}
        Block block=host.mc().world.getBlockState(hit.getBlockPos()).getBlock();
        if(!MaskBlockCatalog.catalogEligible(block,TerrainMorphScreen.SETTINGS.showGlazed)){host.paletteNotice="Нужен полноценный кубический блок";host.refresh();return;}
        String id=Registries.BLOCK.getId(block).toString();
        if(TerrainMorphScreen.SETTINGS.gradientStops.contains(id)){host.paletteNotice="Этот блок уже есть в палитре";host.refresh();return;}
        
        host.activeStop=-1;addGradientStop(id);
        host.paletteNotice="Взят блок под курсором: "+blockLabel(id);host.refresh();
    }

    void updateGradient() { TerrainMorphScreen.SETTINGS.syncGradient(); host.refresh(); }

    void normalizeWeights() {
        if (TerrainMorphScreen.SETTINGS.gradientWeights.size()!=TerrainMorphScreen.SETTINGS.gradientStops.size()) {
            TerrainMorphScreen.SETTINGS.gradientWeights.clear();for (int i=0;i<TerrainMorphScreen.SETTINGS.gradientStops.size();i++) TerrainMorphScreen.SETTINGS.gradientWeights.add(1);
        }
        List<Integer> normalized=GradientWeights.normalize(TerrainMorphScreen.SETTINGS.gradientStops,TerrainMorphScreen.SETTINGS.gradientWeights);
        TerrainMorphScreen.SETTINGS.gradientWeights.clear();TerrainMorphScreen.SETTINGS.gradientWeights.addAll(normalized);
    }

    void addGradientStop(String id) {
        Identifier parsed = Identifier.tryParse(id);
        if (parsed == null || !Registries.BLOCK.containsId(parsed)
                || !MaskBlockCatalog.catalogEligible(Registries.BLOCK.get(parsed),TerrainMorphScreen.SETTINGS.showGlazed)) return;
        if (TerrainMorphScreen.SETTINGS.gradientStops.contains(id)) {
            
            TerrainMorphScreen.SETTINGS.gradientCategory=GradientCategories.infer(id);
            TerrainMorphScreen.SETTINGS.rememberToolMaterials(); TerrainMorphScreen.SETTINGS.category="Кисти"; TerrainMorphScreen.SETTINGS.tool="gradient_brush";TerrainMorphScreen.SETTINGS.activateToolMaterials();TerrainMorphScreen.SETTINGS.syncToolMaterials();
            TerrainMorphScreen.SETTINGS.send("terrainfx studio gradient_brush");TerrainMorphScreen.SETTINGS.syncInternalInfluence();updateGradient();return;
        }
        int addedIndex;
        boolean newlyAdded;
        rememberPalette();
        if (TerrainMorphScreen.SETTINGS.importMode.equals("replace") && host.activeStop>=0 && host.activeStop<TerrainMorphScreen.SETTINGS.gradientStops.size()) {
            addedIndex=host.activeStop;
            TerrainMorphScreen.SETTINGS.gradientStops.set(host.activeStop,id);
            host.activeStop=-1;
            newlyAdded=false;
        } else {
            if (TerrainMorphScreen.SETTINGS.gradientStops.size()>=TerrainMorphScreen.SETTINGS.gradientLimit) {
                host.paletteNotice="Лимит градиента: " + TerrainMorphScreen.SETTINGS.gradientLimit + ". Настройки TerraIDE → Палитра.";
                host.refresh();
                return;
            }
            TerrainMorphScreen.SETTINGS.gradientStops.add(id);TerrainMorphScreen.SETTINGS.gradientWeights.add(1);
            addedIndex=TerrainMorphScreen.SETTINGS.gradientStops.size()-1;
            newlyAdded=true;
        }
        TerrainMorphScreen.SETTINGS.gradientCategory=GradientCategories.infer(id);
        normalizeWeights();
        if(newlyAdded) {
            List<Integer> balanced=GradientWeights.set(TerrainMorphScreen.SETTINGS.gradientStops,TerrainMorphScreen.SETTINGS.gradientWeights,addedIndex,
                    Math.max(1,100/TerrainMorphScreen.SETTINGS.gradientStops.size()));
            TerrainMorphScreen.SETTINGS.gradientWeights.clear();TerrainMorphScreen.SETTINGS.gradientWeights.addAll(balanced);
        }
        TerrainMorphScreen.SETTINGS.rememberToolMaterials(); TerrainMorphScreen.SETTINGS.category="Кисти";TerrainMorphScreen.SETTINGS.tool="gradient_brush";TerrainMorphScreen.SETTINGS.activateToolMaterials();TerrainMorphScreen.SETTINGS.syncToolMaterials();
        TerrainMorphScreen.SETTINGS.send("terrainfx studio gradient_brush");TerrainMorphScreen.SETTINGS.syncInternalInfluence();updateGradient();
    }

    void removeSelectedGradientStops() {
        if(host.multiSelectedStops.isEmpty())return;
        rememberPalette();
        for(int i=TerrainMorphScreen.SETTINGS.gradientStops.size()-1;i>=0;i--) {
            if(host.multiSelectedStops.contains(TerrainMorphScreen.SETTINGS.gradientStops.get(i))) {
                TerrainMorphScreen.SETTINGS.gradientStops.remove(i);TerrainMorphScreen.SETTINGS.gradientWeights.remove(i);
            }
        }
        host.multiSelectedStops.clear();
        host.activeStop=-1;normalizeWeights();
        host.paletteNotice="Выбранные ступени удалены";updateGradient();
    }

    void removeGradientStop(int index) {
        if(index<0||index>=TerrainMorphScreen.SETTINGS.gradientStops.size())return;
        rememberPalette();
        TerrainMorphScreen.SETTINGS.gradientStops.remove(index);TerrainMorphScreen.SETTINGS.gradientWeights.remove(index);
        host.activeStop=-1;host.stopScroll=0;normalizeWeights();
        if(TerrainMorphScreen.SETTINGS.gradientStops.isEmpty()) {TerrainMorphScreen.SETTINGS.showOtherCategories=true;TerrainMorphScreen.SETTINGS.rightFilter="";host.rightPage=0;}
        updateGradient();
    }

    void moveGradientStop(int i,int delta) {
        int to=i+delta;
        if(i<0||to<0||i>=TerrainMorphScreen.SETTINGS.gradientStops.size()||to>=TerrainMorphScreen.SETTINGS.gradientStops.size())return;
        rememberPalette();
        List<String> moved=GradientPalette.move(TerrainMorphScreen.SETTINGS.gradientStops,i,to);
        List<Integer> movedWeights=GradientPalette.move(TerrainMorphScreen.SETTINGS.gradientWeights,i,to);
        TerrainMorphScreen.SETTINGS.gradientStops.clear();TerrainMorphScreen.SETTINGS.gradientStops.addAll(moved);
        TerrainMorphScreen.SETTINGS.gradientWeights.clear();TerrainMorphScreen.SETTINGS.gradientWeights.addAll(movedWeights);
        updateGradient();
    }

    void changeWeight(int index,double x) {
        if(index<0||index>=TerrainMorphScreen.SETTINGS.gradientStops.size())return;
        int percent=(int)Math.round(100*Math.clamp((x-(host.gradientPopupX()+25))/(double)Math.max(1,host.gradientPopupWidth()-97),0,1));
        List<Integer> weighted=GradientWeights.set(TerrainMorphScreen.SETTINGS.gradientStops,TerrainMorphScreen.SETTINGS.gradientWeights,index,percent);
        TerrainMorphScreen.SETTINGS.gradientWeights.clear();TerrainMorphScreen.SETTINGS.gradientWeights.addAll(weighted);
    }

    void reverseGradient() {
        if(TerrainMorphScreen.SETTINGS.gradientStops.size()<2)return;rememberPalette();
        Collections.reverse(TerrainMorphScreen.SETTINGS.gradientStops);Collections.reverse(TerrainMorphScreen.SETTINGS.gradientWeights);updateGradient();
    }

    void clearGradient() {
        if(TerrainMorphScreen.SETTINGS.gradientStops.isEmpty())return;rememberPalette();
        TerrainMorphScreen.SETTINGS.gradientStops.clear();TerrainMorphScreen.SETTINGS.gradientWeights.clear();host.stopScroll=0;host.activeStop=-1;
        host.gradientListScroll=0;
        host.multiSelectedStops.clear();
        TerrainMorphScreen.SETTINGS.showOtherCategories=true;TerrainMorphScreen.SETTINGS.rightFilter="";host.rightPage=0;
        updateGradient();
    }

    void changeGradientCategoryAutomatically(String blockId) {
        String next=GradientCategories.infer(blockId);
        if(!next.equals(TerrainMorphScreen.SETTINGS.gradientCategory)) {
            TerrainMorphScreen.SETTINGS.gradientCategory=next;
            TerrainMorphScreen.SETTINGS.send("terrainfx gradient category "+TerrainMorphScreen.SETTINGS.gradientCategory);
        }
    }

    void sortGradient() {
        if(TerrainMorphScreen.SETTINGS.gradientStops.size()<2)return;rememberPalette();
        MinecraftClient client = MinecraftClient.getInstance();
        List<String> oldStops=new ArrayList<>(TerrainMorphScreen.SETTINGS.gradientStops);
        List<Integer> oldWeights=new ArrayList<>(TerrainMorphScreen.SETTINGS.gradientWeights);
        TerrainMorphScreen.SETTINGS.gradientStops.sort(Comparator.comparingDouble(id -> {
            Integer c = TexturePaletteAnalyzer.color(id);
            if (c == null) {
                Identifier parsed = Identifier.tryParse(id);
                if (parsed != null && Registries.BLOCK.containsId(parsed) && client.world != null)
                    c = Registries.BLOCK.get(parsed).getDefaultState().getMapColor(client.world,
                            BlockPos.ORIGIN).color & 0xFFFFFF;
            }
            return -ColorScience.toLab(c == null ? 0x808080 : c).l();
        }));
        TerrainMorphScreen.SETTINGS.gradientWeights.clear();
        for(String id:TerrainMorphScreen.SETTINGS.gradientStops) TerrainMorphScreen.SETTINGS.gradientWeights.add(oldWeights.get(oldStops.indexOf(id)));
        updateGradient();
    }

    void sampleNearbyPalette() {
        if(host.mc()==null || host.mc().world==null || host.lastWorldX<0 || host.lastWorldY<0) {
            host.paletteNotice="Наведи курсор на участок мира";host.refresh();return;
        }
        BlockHitResult hit=TerrainMorphClient.pickAtCursor(host.mc(),host.lastWorldX,host.lastWorldY,TerrainMorphScreen.SETTINGS.reach);
        if(hit==null) {host.paletteNotice="Нет поверхности под курсором";host.refresh();return;}
        net.minecraft.util.math.Direction.Axis axis=hit.getSide().getAxis();
        java.util.Map<String,Integer> counted=new java.util.HashMap<>();
        for(int a=-3;a<=3;a++)for(int b=-3;b<=3;b++) {
            BlockPos pos=switch(axis) {
                case X -> hit.getBlockPos().add(0,a,b);
                case Z -> hit.getBlockPos().add(a,b,0);
                default -> hit.getBlockPos().add(a,0,b);
            };
            if(!host.mc().world.isChunkLoaded(pos))continue;
            Block block=host.mc().world.getBlockState(pos).getBlock();
            if(!MaskBlockCatalog.catalogEligible(block,TerrainMorphScreen.SETTINGS.showGlazed))continue;
            String id=Registries.BLOCK.getId(block).toString();
            counted.merge(id,1,Integer::sum);
        }
        List<String> imported=counted.entrySet().stream()
                .sorted(java.util.Map.Entry.<String,Integer>comparingByValue().reversed()
                        .thenComparing(java.util.Map.Entry::getKey))
                .limit(12).map(java.util.Map.Entry::getKey).toList();
        if(imported.isEmpty()) {host.paletteNotice="В радиусе нет подходящих кубических блоков";host.refresh();return;}
        rememberPalette();
        GradientImport.Result result=GradientImport.importStops(TerrainMorphScreen.SETTINGS.gradientStops,TerrainMorphScreen.SETTINGS.gradientWeights,
                imported,TerrainMorphScreen.SETTINGS.importMode,TerrainMorphScreen.SETTINGS.gradientLimit);
        TerrainMorphScreen.SETTINGS.gradientStops.clear();TerrainMorphScreen.SETTINGS.gradientStops.addAll(result.stops());
        TerrainMorphScreen.SETTINGS.gradientWeights.clear();TerrainMorphScreen.SETTINGS.gradientWeights.addAll(result.weights());
        
        
        List<Integer> observedWeights=ru.gravityforest.terrainmorph.core.PaletteComposition.blend(
                TerrainMorphScreen.SETTINGS.gradientStops,TerrainMorphScreen.SETTINGS.gradientWeights,counted,TerrainMorphScreen.SETTINGS.importMode);
        TerrainMorphScreen.SETTINGS.gradientWeights.clear();TerrainMorphScreen.SETTINGS.gradientWeights.addAll(observedWeights);
        if("sort".equals(TerrainMorphScreen.SETTINGS.importMode) && TerrainMorphScreen.SETTINGS.gradientStops.size()>=4) {
            List<String> sorted=PerceptualPalette.smoothOrder(TerrainMorphScreen.SETTINGS.gradientStops,paletteSamples(),TerrainMorphScreen.SETTINGS.textureBias);
            List<String> previous=new ArrayList<>(TerrainMorphScreen.SETTINGS.gradientStops);
            List<Integer> shares=new ArrayList<>(TerrainMorphScreen.SETTINGS.gradientWeights);
            TerrainMorphScreen.SETTINGS.gradientStops.clear();TerrainMorphScreen.SETTINGS.gradientStops.addAll(sorted);
            TerrainMorphScreen.SETTINGS.gradientWeights.clear();for(String id:sorted)TerrainMorphScreen.SETTINGS.gradientWeights.add(shares.get(previous.indexOf(id)));
        }
        if(!TerrainMorphScreen.SETTINGS.gradientStops.isEmpty())TerrainMorphScreen.SETTINGS.gradientCategory=GradientCategories.infer(TerrainMorphScreen.SETTINGS.gradientStops.get(0));
        normalizeWeights();TerrainMorphScreen.SETTINGS.syncGradient();
        host.paletteNotice="Участок: "+result.added()+" новых, "+imported.size()+" материалов; доли учтены";
        TerrainMorphScreen.SETTINGS.rightPanel="help";host.refresh();
    }

    void importRecommendations() {
        // What users see in the right-hand recommendation cards / pixel preview
        // is exactly what "+ Все" imports, for both initial and final HSV colors.
        java.util.List<String> additions=new java.util.ArrayList<>();
        boolean replacePalette="replace".equals(TerrainMorphScreen.SETTINGS.importMode);
        for(GradientHelp.Match match:host.helpMatches)
            if((replacePalette || !TerrainMorphScreen.SETTINGS.gradientStops.contains(match.id()))
                    && !additions.contains(match.id())) additions.add(match.id());
        if(!additions.isEmpty())rememberPalette();
        if(!additions.isEmpty()) {
            GradientImport.Result result=GradientImport.importStops(TerrainMorphScreen.SETTINGS.gradientStops,TerrainMorphScreen.SETTINGS.gradientWeights,
                    additions,TerrainMorphScreen.SETTINGS.importMode,TerrainMorphScreen.SETTINGS.gradientLimit);
            TerrainMorphScreen.SETTINGS.gradientStops.clear();TerrainMorphScreen.SETTINGS.gradientStops.addAll(result.stops());
            TerrainMorphScreen.SETTINGS.gradientWeights.clear();TerrainMorphScreen.SETTINGS.gradientWeights.addAll(result.weights());
            host.activeStop=-1;
            // Similarity ranking is not necessarily a smooth gradient order.
            if(("sort".equals(TerrainMorphScreen.SETTINGS.importMode) || "replace".equals(TerrainMorphScreen.SETTINGS.importMode))
                    && TerrainMorphScreen.SETTINGS.gradientStops.size()>=4) {
                List<String> sorted=PerceptualPalette.smoothOrder(TerrainMorphScreen.SETTINGS.gradientStops,paletteSamples(),TerrainMorphScreen.SETTINGS.textureBias);
                List<String> previous=new ArrayList<>(TerrainMorphScreen.SETTINGS.gradientStops);
                List<Integer> weights=new ArrayList<>(TerrainMorphScreen.SETTINGS.gradientWeights);
                TerrainMorphScreen.SETTINGS.gradientStops.clear();TerrainMorphScreen.SETTINGS.gradientStops.addAll(sorted);
                TerrainMorphScreen.SETTINGS.gradientWeights.clear();for(String id:sorted)TerrainMorphScreen.SETTINGS.gradientWeights.add(weights.get(previous.indexOf(id)));
            }
        }
        if(!additions.isEmpty()) {
            
            
            
            TerrainMorphScreen.SETTINGS.gradientCategory=GradientCategories.infer(additions.get(0));
            normalizeWeights();
            TerrainMorphScreen.SETTINGS.rememberToolMaterials(); TerrainMorphScreen.SETTINGS.category="Кисти";TerrainMorphScreen.SETTINGS.tool="gradient_brush";TerrainMorphScreen.SETTINGS.activateToolMaterials();TerrainMorphScreen.SETTINGS.syncToolMaterials();
            TerrainMorphScreen.SETTINGS.send("terrainfx studio gradient_brush");TerrainMorphScreen.SETTINGS.syncInternalInfluence();TerrainMorphScreen.SETTINGS.syncGradient();
        }
        TerrainMorphScreen.SETTINGS.rememberToolMaterials();TerrainMorphScreen.SETTINGS.category="Кисти";TerrainMorphScreen.SETTINGS.tool="gradient_brush";
        TerrainMorphScreen.SETTINGS.activateToolMaterials();TerrainMorphScreen.SETTINGS.syncToolMaterials();host.gradientEditorOpen=false;host.helpScroll=0;
        host.settingsScroll=0;
        host.gradientListScroll=0;
        host.gradientAdvancedOpen=false;
        host.paletteNotice=additions.isEmpty()?"Новых подходящих блоков не найдено"
                :"Палитра: "+TerrainMorphScreen.SETTINGS.gradientStops.size()+" блоков. Список слева.";
        host.refresh();
    }

    void validateSavedGradient() {
        if (host.mc() == null || host.mc().world == null) return;
        List<String> valid = new ArrayList<>();
        List<Integer> shares = new ArrayList<>();
        for (int i=0;i<TerrainMorphScreen.SETTINGS.gradientStops.size();i++) {
            String id=TerrainMorphScreen.SETTINGS.gradientStops.get(i);
            Identifier key=Identifier.tryParse(id);
            if(key!=null && Registries.BLOCK.containsId(key) && MaskBlockCatalog.catalogEligible(Registries.BLOCK.get(key),TerrainMorphScreen.SETTINGS.showGlazed)) {
                valid.add(id);
                shares.add(i<TerrainMorphScreen.SETTINGS.gradientWeights.size()?TerrainMorphScreen.SETTINGS.gradientWeights.get(i):1);
            }
        }
        if(valid.size()!=TerrainMorphScreen.SETTINGS.gradientStops.size()) {
            TerrainMorphScreen.SETTINGS.gradientStops.clear();TerrainMorphScreen.SETTINGS.gradientStops.addAll(valid);
            TerrainMorphScreen.SETTINGS.gradientWeights.clear();TerrainMorphScreen.SETTINGS.gradientWeights.addAll(GradientWeights.normalize(valid,shares));
            host.activeStop=-1;host.stopScroll=0;
        }
    }

}
