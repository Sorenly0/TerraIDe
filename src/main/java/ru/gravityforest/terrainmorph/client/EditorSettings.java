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

/** Persistent editor model; shared by screen instances on the client thread. */
final class EditorSettings {
    private final PreferenceFile preferenceFile=new PreferenceFile();
    private boolean biomeMode(){return tool.equals("biome_brush");}
    String category = "Кисти", tool = "single_brush", harmony = "analog", temperature = "cool";
    String paintBlock = "minecraft:stone";
    String saturationMode = "more";
    int saturationSteps = 1;
    boolean temperatureKeepLight = true;
    boolean squareKernel = false;
    boolean affectOtherBlocks = true;
    boolean fastChunkWrites = false;
    final Set<String> fallingFoundationTools = new HashSet<>();
    final Set<String> internalInfluenceTools = new HashSet<>();
    final Set<String> sourceBlocks = new HashSet<>();
    final Set<String> targetBlocks = new HashSet<>();
    int radius = 6, brushHeight = 6, reach = 64, kernel = 1, strength = 100, slope = 2, cameraStep=5, cameraFlySpeed=48;
    String brushShape = "circle";
    int natureAngle = 48, natureMoisture = 55, naturePatch = 12, natureDetail = 25;
    int natureMinY = -64, natureMaxY = 320, natureSeed = 0;
    boolean heightMaskEnabled = false;
    int natureFeather = 8, natureStrataThickness = 7, natureStrataTilt = 1;
    String natureEnvironment = NatureEnvironment.AUTO;
    String natureGeology="auto";
    String natureGrassMode="natural";
    int standardSettingsPage = 0;
    int natureSettingsPage = 1;
    final NatureProfileStore natureProfiles = new NatureProfileStore();
    String importMode = "replace";
    String previewTerrain = "ground";
    int previewPatchSize = 12;
    String worldPreviewMode = "off";
    boolean compareBefore = false;
    String source = "all", mode = "safe", biome = "minecraft:plains";
    String paintMask = PaintMask.SAME;
    String sourceMask = SourceBlockMask.EXCLUDE, targetMask = PaintMask.SAME;
    final Map<String, ToolMaterials> toolMaterials = new java.util.HashMap<>();
    String rightPanel = "help", helpSearch = "all";
    int helpHue=155, helpSat=50, helpLight=50, helpColorWeight=65, helpVariation=35;
    int wheelStage=0, endHue=215, endSat=65, endLight=40;
    int helpRgb=HsvColor.rgb(helpHue,helpSat,helpLight);
    int endRgb=HsvColor.rgb(endHue,endSat,endLight);
    boolean showGlazed;
    int gradientLimit = ru.gravityforest.terrainmorph.core.GradientLimit.DEFAULT;
    boolean gradientContinue = true;
    String gradientCurve = "linear";
    int gradientSoftness = 70;
    String rampSpace = "oklab";
    int rampSteps = 6, textureBias = 20;
    String gradientCategory = "stone";
    final List<String> gradientStops = new ArrayList<>(List.of(
            "minecraft:calcite", "minecraft:tuff", "minecraft:stone", "minecraft:deepslate", "minecraft:blackstone"));
    String rightFilter = "";
    boolean showOtherCategories = false;
    boolean paletteSettingsOpen = false;
    final List<Integer> gradientWeights = new ArrayList<>(List.of(20, 20, 20, 20, 20));
    boolean invertCamera = true;
    TextureColorMath.Statistic statistic = TextureColorMath.Statistic.MEDIAN;
    final Set<String> selected = new HashSet<>();
    String searchText = "";
    private record ToolMaterials(String mask, Set<String> blocks) { }

    void rememberToolMaterials() {
        if (!tool.equals("biome_brush"))
            toolMaterials.put(tool, new ToolMaterials(targetMask, Set.copyOf(targetBlocks)));
    }
    void activateToolMaterials() {
        // The explicit brush uses paintBlock, the gradient brush uses gradientStops.
        // Every other tool chooses replacements automatically. Do not silently
        // inherit obsolete custom target masks saved by older editor releases.
        targetMask = ToolMaterialPolicy.defaultAutomaticMask(tool);
        targetBlocks.clear();
    }
    void syncToolMaterials() {
        send("terrainfx target-mask " + targetMask);
        send("terrainfx target-block clear");
        for (String id : targetBlocks) send("terrainfx target-block add " + id);
    }
    void saveToolMaterials() {
        rememberToolMaterials();
        savePreferences();
    }



    // RGB is authoritative for channel sliders; rounded HSV is only the picker representation.


    void syncInternalInfluence() {
        if (!biomeMode()) send("terrainfx internal-influence " +
                (ToolSliderCatalog.usesNeighbourSamples(tool) && internalInfluenceTools.contains(tool) ? 1 : 0));
    }


    
    Path prefPath() { return FabricLoader.getInstance().getConfigDir().resolve("terrainmorph/editor.properties"); }
    void loadPreferences() {
        preferenceFile.invalidate();
        if (!Files.exists(prefPath())) return;
        Properties p = new Properties();
        try (java.io.Reader reader = Files.newBufferedReader(prefPath())) {
            p.load(reader);
            radius = Math.clamp(Integer.parseInt(p.getProperty("radius", "6")), 1, 16);
            brushShape=p.getProperty("brushShape","circle");
            if(!BrushFootprint.valid(brushShape))brushShape="circle";
            brushHeight=Math.clamp(Integer.parseInt(p.getProperty("brushHeight","6")),1,16);
            reach = Math.clamp(Integer.parseInt(p.getProperty("reach", "64")), 8, 768);
            kernel = Math.clamp(Integer.parseInt(p.getProperty("kernel", "1")), 1, 3);
            strength = Math.clamp(Integer.parseInt(p.getProperty("strength", "100")), 0, 100);
            slope = Math.clamp(Integer.parseInt(p.getProperty("slope", "2")), 0, 8);
            cameraStep=Math.clamp(Integer.parseInt(p.getProperty("cameraStep","5")),1,20);
            // Migrate the 0.6.23 default (20 blocks/s) to the new useful editor default.
            int savedFlightSpeed = Integer.parseInt(p.getProperty("cameraFlySpeed", "48"));
            cameraFlySpeed = Math.clamp(savedFlightSpeed == 20 ? 48 : savedFlightSpeed, 5, 120);
            natureAngle=Math.clamp(Integer.parseInt(p.getProperty("natureAngle","48")),0,90);
            natureMoisture=Math.clamp(Integer.parseInt(p.getProperty("natureMoisture","55")),0,100);
            naturePatch=Math.clamp(Integer.parseInt(p.getProperty("naturePatch","12")),3,32);
            natureDetail=Math.clamp(Integer.parseInt(p.getProperty("natureDetail","25")),0,100);
            natureMinY=Math.clamp(Integer.parseInt(p.getProperty("natureMinY","-64")),-64,320);
            natureMaxY=Math.clamp(Integer.parseInt(p.getProperty("natureMaxY","320")),natureMinY,320);
            heightMaskEnabled=Boolean.parseBoolean(p.getProperty("heightMaskEnabled","false"));
            natureSeed=Math.clamp(Integer.parseInt(p.getProperty("natureSeed","0")),0,9999);
            natureFeather=Math.clamp(Integer.parseInt(p.getProperty("natureFeather","8")),0,30);
            natureStrataThickness=Math.clamp(Integer.parseInt(p.getProperty("natureStrataThickness","7")),2,24);
            natureStrataTilt=Math.clamp(Integer.parseInt(p.getProperty("natureStrataTilt","1")),-8,8);
            String loadedEnvironment=p.getProperty("natureEnvironment",NatureEnvironment.AUTO);
            natureEnvironment=NatureEnvironment.valid(loadedEnvironment)
                    ? loadedEnvironment : NatureEnvironment.AUTO;
            natureGeology=p.getProperty("natureGeology","auto");
            if(!GeologyProfile.validMode(natureGeology))natureGeology="auto";
            natureGrassMode=p.getProperty("natureGrassMode","natural").equals("mostly")?"mostly":"natural";
            natureProfiles.clear();
            for (Tool natureTool : NATURE) {
                String value = p.getProperty("natureProfile." + natureTool.id, "");
                int[] values = NatureSettingsProfile.parse(value);
                if (values != null) natureProfiles.save(natureTool.id, values);
            }
            for (int i=0;i<SHORTCUT_ACTIONS.length;i++) {
                int parsed=Integer.parseInt(p.getProperty("shortcut."+SHORTCUT_ACTIONS[i],Integer.toString(SHORTCUT_DEFAULTS[i])));
                if(parsed>='A' && parsed<='Z')shortcutKeys.put(SHORTCUT_ACTIONS[i],parsed);
            }
            standardSettingsPage=Math.clamp(Integer.parseInt(p.getProperty("standardSettingsPage","0")),0,1);
            previewTerrain=p.getProperty("previewTerrain","ground");
            String loadedWorldPreview=p.getProperty("worldPreviewMode","off");
            worldPreviewMode=loadedWorldPreview.equals("colors")||loadedWorldPreview.equals("coverage")
                    ?loadedWorldPreview:"off";
            compareBefore=Boolean.parseBoolean(p.getProperty("worldCompareBefore","false"));
            previewPatchSize=Math.clamp(Integer.parseInt(p.getProperty("previewPatchSize","12")),4,32);
            importMode = GradientImport.validMode(p.getProperty("gradientImportMode", "replace"))
                    ? p.getProperty("gradientImportMode", "replace") : "append";
            sourceMask=p.getProperty("sourceMask",PaintMask.ALL);
            targetMask=p.getProperty("targetMask",p.getProperty("paintMask",PaintMask.SAME));
            if(!PaintMask.valid(sourceMask))sourceMask=PaintMask.ALL;
            if(!PaintMask.valid(targetMask))targetMask=PaintMask.SAME;
            // Old ALL meant an unrestricted source. Exclusion with an empty list is its equivalent.
            if (PaintMask.ALL.equals(sourceMask) || PaintMask.SAME.equals(sourceMask)) sourceMask=SourceBlockMask.EXCLUDE;
            rightPanel=p.getProperty("rightPanel","help");
            if(!rightPanel.equals("help") && !rightPanel.equals("masks"))rightPanel="help";
            paintBlock=p.getProperty("paintBlock","minecraft:stone");
            helpSearch=p.getProperty("helpSearch","all");
            helpHue=Math.clamp(Integer.parseInt(p.getProperty("helpHue","155")),0,359);
            helpSat=Math.clamp(Integer.parseInt(p.getProperty("helpSat","50")),0,100);
            helpLight=Math.clamp(Integer.parseInt(p.getProperty("helpLight","50")),0,100);
            helpColorWeight=Math.clamp(Integer.parseInt(p.getProperty("helpColorWeight","65")),0,100);
            helpVariation=Math.clamp(Integer.parseInt(p.getProperty("helpVariation","35")),0,100);
            wheelStage=Math.clamp(Integer.parseInt(p.getProperty("wheelStage","0")),0,1);
            endHue=Math.clamp(Integer.parseInt(p.getProperty("endHue","215")),0,359);
            endSat=Math.clamp(Integer.parseInt(p.getProperty("endSat","65")),0,100);
            endLight=Math.clamp(Integer.parseInt(p.getProperty("endLight","40")),0,100);
            helpRgb=readSavedRgb(p.getProperty("helpRgb"),HsvColor.rgb(helpHue,helpSat,helpLight));
            endRgb=readSavedRgb(p.getProperty("endRgb"),HsvColor.rgb(endHue,endSat,endLight));
            // Exact RGB is the source of truth when restoring saved colors.
            int[] firstHsv=HsvColor.hsv(helpRgb),lastHsv=HsvColor.hsv(endRgb);
            helpHue=firstHsv[0];helpSat=firstHsv[1];helpLight=firstHsv[2];
            endHue=lastHsv[0];endSat=lastHsv[1];endLight=lastHsv[2];
            category = p.getProperty("category", "Тон");
            String oldCategory=category;
            String loadedMask=p.getProperty("paintMask",PaintMask.SAME);
            paintMask=PaintMask.valid(loadedMask)?loadedMask:PaintMask.SAME;
            tool = p.getProperty("tool", "tonal_dark");
            if ("Биомы".equals(oldCategory)) {category="Природа";tool="biome_brush";}
            if ("Маски".equals(oldCategory)) category="Тон";
            if (tool.equals("biome_brush"))category="Природа";
            if (tool.equals("single_brush") || tool.equals("gradient_brush"))category="Кисти";
            if (NatureBrush.isNatureTool(tool)) applyStoredNatureProfile(tool);
            harmony = p.getProperty("harmony", harmony);
            temperature = p.getProperty("temperature", temperature);
            saturationMode = p.getProperty("saturationMode", "more");
            if(!saturationMode.equals("more")&&!saturationMode.equals("less"))saturationMode="more";
            saturationSteps=Math.clamp(Integer.parseInt(p.getProperty("saturationSteps","1")),1,4);
            temperatureKeepLight=Boolean.parseBoolean(p.getProperty("temperatureKeepLight","true"));
            squareKernel=Boolean.parseBoolean(p.getProperty("squareKernel","false"));
            affectOtherBlocks=Boolean.parseBoolean(p.getProperty("affectOtherBlocks","true"));
            fastChunkWrites=Boolean.parseBoolean(p.getProperty("fastChunkWrites","false"));
            internalInfluenceTools.clear();
            for (String key:p.getProperty("internalInfluenceTools","").split(";"))
                if (!key.isBlank()) internalInfluenceTools.add(key);
            fallingFoundationTools.clear();
            for(String key:p.getProperty("fallingFoundationTools","").split(";"))
                if(!key.isBlank())fallingFoundationTools.add(key);
            targetBlocks.clear();
            for(String id:p.getProperty("targetBlocks","").split(";"))
                if(!id.isBlank() && targetBlocks.size()<128)targetBlocks.add(id);
            sourceBlocks.clear();
            for(String id:p.getProperty("sourceBlocks","").split(";")) {
                if(!id.isBlank() && sourceBlocks.size()<128)sourceBlocks.add(id);
            }
            if (SourceBlockMask.EXCLUDE.equals(sourceMask)
                    && !"exclude".equals(p.getProperty("sourceMask", PaintMask.ALL))) sourceBlocks.clear();
            toolMaterials.clear();
            for (Tool[] group : ToolCatalog.ALL_TOOL_GROUPS) for (Tool candidate : group) {
                String prefix = "toolMaterials." + candidate.id + ".";
                String savedMode = p.getProperty(prefix + "mode");
                if (savedMode == null) continue;
                if (!PaintMask.valid(savedMode) || PaintMask.EXCLUDE.equals(savedMode)) savedMode=PaintMask.SAME;
                Set<String> materialBlocks = new HashSet<>();
                for (String id : p.getProperty(prefix + "blocks", "").split(";"))
                    if (!id.isBlank() && materialBlocks.size() < 128) materialBlocks.add(id);
                toolMaterials.put(candidate.id, new ToolMaterials(savedMode, Set.copyOf(materialBlocks)));
            }
            // Migrate the selected legacy output mask, preserving the original selected tool.
            if (!toolMaterials.containsKey(tool) && !tool.equals("biome_brush"))
                toolMaterials.put(tool, new ToolMaterials(targetMask, Set.copyOf(targetBlocks)));
            if(tool.equals("sat_more") || tool.equals("sat_less")) {
                saturationMode=tool.equals("sat_more")?"more":"less";
                tool="saturation";
            }
            activateToolMaterials();
            source = p.getProperty("source", source);
            mode = p.getProperty("mode", mode);
            biome = p.getProperty("biome", biome);
            showGlazed = Boolean.parseBoolean(p.getProperty("showGlazed", "false"));
            invertCamera = Boolean.parseBoolean(p.getProperty("invertCamera", "true"));
            statistic = "MEAN".equals(p.getProperty("statistic", "MEDIAN"))
                    ? TextureColorMath.Statistic.MEAN : TextureColorMath.Statistic.MEDIAN;
            gradientLimit = ru.gravityforest.terrainmorph.core.GradientLimit.restore(
                    Integer.parseInt(p.getProperty("gradientLimit", "24")));
            gradientContinue = Boolean.parseBoolean(p.getProperty("gradientContinue", "true"));
            gradientSoftness = Math.clamp(Integer.parseInt(p.getProperty("gradientSoftness", "70")), 0, 100);
            rampSpace = "oklch".equals(p.getProperty("rampSpace", "oklab")) ? "oklch" : "oklab";
            rampSteps = Math.clamp(Integer.parseInt(p.getProperty("rampSteps", "6")), 3, 12);
            textureBias = Math.clamp(Integer.parseInt(p.getProperty("textureBias", "20")), 0, 60);
            String loadedCurve = p.getProperty("gradientCurve", "linear");
            gradientCurve = ru.gravityforest.terrainmorph.core.GradientBezier.valid(loadedCurve)
                    ? loadedCurve : "linear";
            String storedCategory = p.getProperty("gradientCategory", "stone");
            gradientCategory = GradientCategories.valid(storedCategory) ? storedCategory : "stone";
            gradientStops.clear();
            for (String id : p.getProperty("gradientStops", "minecraft:calcite;minecraft:tuff;minecraft:stone;minecraft:deepslate;minecraft:blackstone").split(";")) {
                Identifier parsed = Identifier.tryParse(id);
                
                
                if (parsed != null && Registries.BLOCK.containsId(parsed)
                        && !parsed.getPath().equals("air") && !parsed.getPath().equals("cave_air")
                        && !parsed.getPath().equals("void_air")
                        && gradientStops.size() < ru.gravityforest.terrainmorph.core.GradientLimit.MAX && !gradientStops.contains(id)) gradientStops.add(id);
            }
            rightFilter = p.getProperty("rightFilter", "");
            showOtherCategories = Boolean.parseBoolean(p.getProperty("showOtherCategories", "false"));
            paletteSettingsOpen = Boolean.parseBoolean(p.getProperty("paletteSettingsOpen", "false"));
            List<Integer> storedWeights = new ArrayList<>();
            for (String value : p.getProperty("gradientWeights", "").split(";")) {
                try { if(!value.isBlank()) storedWeights.add(Math.clamp(Integer.parseInt(value),0,100)); }
                catch (NumberFormatException ignored) { storedWeights.clear(); break; }
            }
            if (storedWeights.size()!=gradientStops.size()) {
                storedWeights.clear();for(int i=0;i<gradientStops.size();i++) storedWeights.add(1);
            }
            gradientWeights.clear();gradientWeights.addAll(GradientWeights.normalize(gradientStops,storedWeights));
            selected.clear();
            for (String id : p.getProperty("selected", "").split(";")) if (!id.isBlank()) selected.add(id);
        } catch (IOException | NumberFormatException exception) {
            System.err.println("TerrainMorph: cannot load settings: " + exception.getMessage());
        }
    }
    int readSavedRgb(String saved,int fallback) {
        if(saved==null)return fallback;
        try {
            int rgb=Integer.parseInt(saved);
            return rgb>=0 && rgb<=0xFFFFFF?rgb:fallback;
        } catch(NumberFormatException ignored) {
            return fallback;
        }
    }

    void savePreferences() {
        Properties p = new Properties();
        p.setProperty("radius", "" + radius);
        p.setProperty("brushShape",brushShape);
        p.setProperty("brushHeight",Integer.toString(brushHeight));
        p.setProperty("reach", "" + reach);
        p.setProperty("kernel", "" + kernel);
        p.setProperty("strength", "" + strength);
        p.setProperty("slope", "" + slope);
        
        p.setProperty("cameraStep",""+cameraStep);
        p.setProperty("cameraFlySpeed",""+cameraFlySpeed);
        p.setProperty("natureAngle",Integer.toString(natureAngle));
        p.setProperty("natureMoisture",Integer.toString(natureMoisture));
        p.setProperty("naturePatch",Integer.toString(naturePatch));
        p.setProperty("natureDetail",Integer.toString(natureDetail));
        p.setProperty("natureMinY",Integer.toString(natureMinY));
        p.setProperty("natureMaxY",Integer.toString(natureMaxY));
        p.setProperty("heightMaskEnabled", Boolean.toString(heightMaskEnabled));
        p.setProperty("natureSeed",Integer.toString(natureSeed));
        p.setProperty("natureFeather",Integer.toString(natureFeather));
        p.setProperty("natureStrataThickness",Integer.toString(natureStrataThickness));
        p.setProperty("natureStrataTilt",Integer.toString(natureStrataTilt));
        p.setProperty("natureEnvironment",natureEnvironment);
        p.setProperty("natureGeology",natureGeology);
        p.setProperty("natureGrassMode",natureGrassMode);
        rememberCurrentNatureProfile();
        for (Map.Entry<String, int[]> entry : natureProfiles.entries())
            p.setProperty("natureProfile." + entry.getKey(), NatureSettingsProfile.format(entry.getValue()));
        for (String action:SHORTCUT_ACTIONS)
            p.setProperty("shortcut."+action,Integer.toString(shortcutKeys.get(action)));
        p.setProperty("standardSettingsPage",Integer.toString(standardSettingsPage));
        p.setProperty("previewTerrain",previewTerrain);
        p.setProperty("worldPreviewMode",worldPreviewMode);
        p.setProperty("worldCompareBefore",Boolean.toString(compareBefore));
        p.setProperty("previewPatchSize",Integer.toString(previewPatchSize));
        p.setProperty("gradientImportMode",importMode);
        p.setProperty("sourceMask",sourceMask);
        p.setProperty("targetMask",targetMask);
        p.setProperty("rightPanel",rightPanel);
        p.setProperty("paintBlock",paintBlock);
        p.setProperty("fallingFoundationTools",String.join(";",fallingFoundationTools));
        p.setProperty("internalInfluenceTools",String.join(";",internalInfluenceTools));
        p.setProperty("affectOtherBlocks",Boolean.toString(affectOtherBlocks));
        p.setProperty("fastChunkWrites",Boolean.toString(fastChunkWrites));
        p.setProperty("helpSearch",helpSearch);
        p.setProperty("helpRgb",Integer.toString(helpRgb));
        p.setProperty("endRgb",Integer.toString(endRgb));
        p.setProperty("helpHue",""+helpHue);
        p.setProperty("helpSat",""+helpSat);
        p.setProperty("helpLight",""+helpLight);
        p.setProperty("helpColorWeight",""+helpColorWeight);
        p.setProperty("helpVariation",""+helpVariation);
        p.setProperty("wheelStage",""+wheelStage);
        p.setProperty("endHue",""+endHue);
        p.setProperty("endSat",""+endSat);
        p.setProperty("endLight",""+endLight);
        p.setProperty("category", category);
        p.setProperty("paintMask",paintMask);
        p.setProperty("tool", tool);
        p.setProperty("harmony", harmony);
        p.setProperty("temperature", temperature);
        p.setProperty("saturationMode",saturationMode);
        p.setProperty("saturationSteps",Integer.toString(saturationSteps));
        p.setProperty("temperatureKeepLight",Boolean.toString(temperatureKeepLight));
        p.setProperty("squareKernel",Boolean.toString(squareKernel));
        p.setProperty("sourceBlocks",String.join(";",new java.util.TreeSet<>(sourceBlocks)));
        p.setProperty("targetBlocks",String.join(";",new java.util.TreeSet<>(targetBlocks)));
        rememberToolMaterials();
        for (Map.Entry<String, ToolMaterials> entry : toolMaterials.entrySet()) {
            String prefix = "toolMaterials." + entry.getKey() + ".";
            p.setProperty(prefix + "mode", entry.getValue().mask());
            p.setProperty(prefix + "blocks", String.join(";", new java.util.TreeSet<>(entry.getValue().blocks())));
        }
        p.setProperty("source", source);
        p.setProperty("mode", mode);
        p.setProperty("biome", biome);
        p.setProperty("showGlazed", "" + showGlazed);
        p.setProperty("invertCamera", "" + invertCamera);
        p.setProperty("statistic", statistic.name());
        p.setProperty("selected", String.join(";", selected));
        p.setProperty("gradientLimit", Integer.toString(gradientLimit));
        p.setProperty("gradientContinue", Boolean.toString(gradientContinue));
        p.setProperty("gradientCurve", gradientCurve);
        p.setProperty("gradientSoftness", Integer.toString(gradientSoftness));
        p.setProperty("rampSpace", rampSpace);
        p.setProperty("rampSteps", Integer.toString(rampSteps));
        p.setProperty("textureBias", Integer.toString(textureBias));
        p.setProperty("gradientCategory", gradientCategory);
        p.setProperty("gradientStops", String.join(";", gradientStops));
        p.setProperty("gradientWeights", gradientWeights.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(";")));
        p.setProperty("showOtherCategories", Boolean.toString(showOtherCategories));
        p.setProperty("paletteSettingsOpen", Boolean.toString(paletteSettingsOpen));
        p.setProperty("rightFilter", rightFilter);
        try {
            preferenceFile.save(prefPath(),p);
        } catch (IOException exception) { System.err.println("TerrainMorph: cannot save settings: " + exception.getMessage()); }
    }
    void sync(MinecraftClient client) {
        activateToolMaterials();
        send("terrainfx paint-block " + paintBlock);
        send("terrainfx radius " + radius);
        send("terrainfx brush-shape " + brushShape);
        send("terrainfx brush-height " + brushHeight);
        send("terrainfx reach " + reach);
        send("terrainfx kernel " + kernel);
        send("terrainfx strength " + strength);
        send("terrainfx affect-other-blocks " + (affectOtherBlocks ? 1 : 0));
        send("terrainfx fast-chunk-writes " + (fastChunkWrites ? 1 : 0));
        send("terrainfx slope " + slope);
        send("terrainfx source " + source);
        send("terrainfx palette mode " + mode);
        send("terrainfx mask " + paintMask);
        send("terrainfx source-mask " + sourceMask);
        send("terrainfx target-mask " + targetMask);
        if (!biomeMode()) {
            send("terrainfx studio " + tool);
            send("terrainfx falling-foundation " + (fallingFoundationTools.contains(tool)?"on":"off"));
            syncInternalInfluence();
        }
        send("terrainfx harmony " + harmony);
        send("terrainfx temperature " + temperature);
        send("terrainfx saturation-mode " + saturationMode);
        send("terrainfx saturation-steps " + saturationSteps);
        send("terrainfx temperature-light " + (temperatureKeepLight?"keep":"free"));
        send("terrainfx kernel-shape " + (squareKernel?"square":"circle"));
        send("terrainfx nature cliff-angle " + natureAngle);
        send("terrainfx nature moisture " + natureMoisture);
        send("terrainfx nature patch-size " + naturePatch);
        send("terrainfx nature detail " + natureDetail);
        send("terrainfx nature min-y " + natureMinY);
        send("terrainfx nature max-y " + natureMaxY);
        send("terrainfx height-mask " + (heightMaskEnabled ? 1 : 0));
        send("terrainfx nature seed " + natureSeed);
        send("terrainfx nature feather " + natureFeather);
        send("terrainfx nature strata-thickness " + natureStrataThickness);
        send("terrainfx nature strata-tilt " + natureStrataTilt);
        send("terrainfx nature environment " + natureEnvironment);
        send("terrainfx nature geology " + natureGeology);
        send("terrainfx nature grass-mode " + natureGrassMode);
        send("terrainfx source-block clear");
        for (String id : sourceBlocks) send("terrainfx source-block add " + id);
        send("terrainfx target-block clear");
        for (String id : targetBlocks) send("terrainfx target-block add " + id);
        syncGradient();
        if (mode.equals("custom")) {
            send("terrainfx palette clear");
            for (String id : selected) send("terrainfx palette add " + id);
        }
    }
    void send(String command) { TerrainMorphClient.send(MinecraftClient.getInstance(), command); }
    void syncGradient() {
        send("terrainfx gradient limit " + gradientLimit);
        send("terrainfx gradient clear");
        for (String id : gradientStops) send("terrainfx gradient add " + id);
        send("terrainfx gradient mode " + (gradientContinue ? "continue" : "overwrite"));
        send("terrainfx gradient curve " + gradientCurve);
        send("terrainfx gradient softness " + gradientSoftness);
        send("terrainfx gradient category " + gradientCategory);
        sendGradientWeights();
    }
    void sendGradientWeights() {
        if (gradientStops.isEmpty() || gradientWeights.size()!=gradientStops.size()) return;
        send("terrainfx gradient weights " + gradientWeights.stream().map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(",")));
    }
    int[] currentNatureProfile() {
        return new int[] {natureAngle,natureMoisture,naturePatch,natureDetail,natureMinY,natureMaxY,
                natureSeed,natureFeather,natureStrataThickness,natureStrataTilt};
    }
    void rememberCurrentNatureProfile() {
        if (NatureBrush.isNatureTool(tool)) natureProfiles.save(tool,currentNatureProfile());
    }
    void applyStoredNatureProfile(String id) {
        int[] safe = natureProfiles.load(id);
        if (safe == null) return;
        natureAngle=safe[0];natureMoisture=safe[1];naturePatch=safe[2];natureDetail=safe[3];
        natureSeed=safe[6];natureFeather=safe[7];
        natureStrataThickness=safe[8];natureStrataTilt=safe[9];
    }
    void syncNatureProfile() {
        send("terrainfx nature cliff-angle " + natureAngle);
        send("terrainfx nature moisture " + natureMoisture);
        send("terrainfx nature patch-size " + naturePatch);
        send("terrainfx nature detail " + natureDetail);
        send("terrainfx nature min-y " + natureMinY);
        send("terrainfx nature max-y " + natureMaxY);
        send("terrainfx height-mask " + (heightMaskEnabled ? 1 : 0));
        send("terrainfx nature seed " + natureSeed);
        send("terrainfx nature feather " + natureFeather);
        send("terrainfx nature strata-thickness " + natureStrataThickness);
        send("terrainfx nature strata-tilt " + natureStrataTilt);
        send("terrainfx nature environment " + natureEnvironment);
        send("terrainfx nature geology " + natureGeology);
        send("terrainfx nature grass-mode " + natureGrassMode);
    }

}
