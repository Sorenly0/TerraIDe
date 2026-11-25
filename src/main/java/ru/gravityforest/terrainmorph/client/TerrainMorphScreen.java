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


public final class TerrainMorphScreen extends Screen {
    private static String category = "Кисти", tool = "single_brush", harmony = "analog", temperature = "cool";
    private static String paintBlock = "minecraft:stone";
    private static String saturationMode = "more";
    private static int saturationSteps = 1;
    private static boolean temperatureKeepLight = true;
    private static boolean squareKernel = false;
    private static boolean affectOtherBlocks = true;
    private static boolean fastChunkWrites = false;
    
    private static final Set<String> fallingFoundationTools = new HashSet<>();
    private static final Set<String> internalInfluenceTools = new HashSet<>();
    private static void syncInternalInfluence() {
        if (!biomeMode()) send("terrainfx internal-influence " +
                (ToolSliderCatalog.usesNeighbourSamples(tool) && internalInfluenceTools.contains(tool) ? 1 : 0));
    }
    private static final Set<String> sourceBlocks = new HashSet<>();
    private static final Set<String> targetBlocks = new HashSet<>();
    
    private String maskDialog = null, maskDialogCategory = null;
    private String maskBatchNotice = "";
    private boolean hsvEyedropperActive;
    private TextFieldWidget maskSearch;
    private final MaskBlockCatalog.Session blockPickerCatalog=new MaskBlockCatalog.Session();
    private Set<String> selectedMaskCache=Set.of();
    private List<String> selectedMaskSorted=List.of();
    private long selectedMaskRevision=-1;
    private int maskSelectedScroll;
    
    private static final OperationTimeline OPERATIONS = EditorOperationFeedback.operations();
    private static final java.util.ArrayDeque<String> RECENT_BLOCKS = EditorOperationFeedback.recentBlocks();
    public static void biomeRequested() { EditorOperationFeedback.biomeRequested(); }
    // UI-only caches: no OpenGL textures, automatically bounded to the current screen.
    private int hsvCachedHue = -1;
    private int hsvCachedSize = -1;
    private int[] hsvColumnColors = new int[0];
    private int[] hueBarColors = new int[0];
    private List<String> cachedAuditStops = List.of();
    private long cachedAuditRevision = -1;
    private PerceptualPalette.Audit cachedAudit;
    private List<String> cachedPatchStops = List.of();
    private List<Integer> cachedPatchShares = List.of();
    private String cachedPatchTerrain = "";
    private int cachedPatchSize = -1, cachedPatchSeed, cachedPatchCols;
    private long cachedPatchRevision = -1;
    private int[] cachedPatchColors = new int[0];
    private List<GradientHelp.Match> cachedRecommendedMatches = List.of();
    private int cachedRecommendedColumns = -1, cachedRecommendedRows = -1;
    private int cachedRecommendedPatchSize = -1, cachedRecommendedSeed = -1;
    private String cachedRecommendedTerrain = "";
    private long cachedRecommendedRevision = -1;
    private int[] cachedRecommendedColors = new int[0];
    private final java.util.Map<String, ItemStack> itemIconCache = new java.util.LinkedHashMap<>(128, .75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, ItemStack> eldest) {
            return size() > 128;
        }
    };

    private ItemStack itemIcon(String id) {
        ItemStack cached = itemIconCache.get(id);
        if (cached != null) return cached;
        Identifier identifier = Identifier.tryParse(id);
        if (identifier == null || !Registries.BLOCK.containsId(identifier)) return ItemStack.EMPTY;
        ItemStack created = new ItemStack(Registries.BLOCK.get(identifier).asItem());
        itemIconCache.put(id, created);
        return created;
    }

    private PerceptualPalette.Audit auditPalette() {
        long revision = TexturePaletteAnalyzer.revision();
        if (cachedAudit == null || cachedAuditRevision != revision || !cachedAuditStops.equals(gradientStops)) {
            cachedAudit = PerceptualPalette.audit(paletteSamples());
            cachedAuditStops = List.copyOf(gradientStops);
            cachedAuditRevision = revision;
        }
        return cachedAudit;
    }

    private int[] patchColors(int columns, int rows) {
        List<Integer> shares = GradientWeights.normalize(gradientStops, gradientWeights);
        long revision = TexturePaletteAnalyzer.revision();
        if (cachedPatchCols != columns || cachedPatchColors.length != columns * rows
                || cachedPatchSize != previewPatchSize || cachedPatchSeed != natureSeed
                || cachedPatchRevision != revision || !cachedPatchTerrain.equals(previewTerrain)
                || !cachedPatchStops.equals(gradientStops) || !cachedPatchShares.equals(shares)) {
            int[] colors = new int[columns * rows];
            int[] palette = new int[gradientStops.size()];
            for (int i = 0; i < palette.length; i++) palette[i] = 0xFF000000 | actualColor(gradientStops.get(i));
            ru.gravityforest.terrainmorph.core.PalettePatchPreview.Prepared distribution =
                    ru.gravityforest.terrainmorph.core.PalettePatchPreview.prepare(
                            shares, previewPatchSize, natureSeed, previewTerrain);
            for (int row = 0; row < rows; row++) for (int col = 0; col < columns; col++) {
                int index = distribution.pick(col, row);
                colors[row * columns + col] = index >= 0 && index < palette.length ? palette[index] : EditorPalette.PANEL;
            }
            cachedPatchColors = colors;
            cachedPatchCols = columns;
            cachedPatchSize = previewPatchSize;
            cachedPatchSeed = natureSeed;
            cachedPatchRevision = revision;
            cachedPatchTerrain = previewTerrain;
            cachedPatchStops = List.copyOf(gradientStops);
            cachedPatchShares = List.copyOf(shares);
        }
        return cachedPatchColors;
    }

    private int operationScroll = 0;
    private static final int OPERATION_ROWS = 5;
    public static void resetSessionHistory() { OPERATIONS.clear(); }
    private static void rememberPaintBlock(String id) { EditorOperationFeedback.rememberPaintBlock(id); }
    public static boolean captureOperationFeedback(String raw) { return EditorOperationFeedback.capture(raw); }
    private int maskDialogScroll = 0;
    private int maskScrollGrab=-1;
    private static int radius = 6, brushHeight = 6, reach = 64, kernel = 1, strength = 100, slope = 2, cameraStep=5, cameraFlySpeed=48;
    private static String brushShape = "circle";
    private static int natureAngle = 48, natureMoisture = 55, naturePatch = 12, natureDetail = 25;
    private static int natureMinY = -64, natureMaxY = 320, natureSeed = 0;
    private static boolean heightMaskEnabled = false;
    private static int natureFeather = 8, natureStrataThickness = 7, natureStrataTilt = 1;
    private static String natureEnvironment = NatureEnvironment.AUTO;
    private static String natureGeology="auto";
    private static String natureGrassMode="natural";
    private boolean natureEnvironmentOpen = false;
    private static int standardSettingsPage = 0;
    private static int natureSettingsPage = 1; 
    private static final NatureProfileStore natureProfiles = new NatureProfileStore();
    private static String importMode = "replace";
    private static String previewTerrain = "ground";
    private static int previewPatchSize = 12;
    
    private static String worldPreviewMode = "off"; 
    private static boolean compareBefore = false;
    private boolean manualOpen = false;
    private int manualPage = 0;
    private int manualCategoryIndex = 0;
    private int manualToolIndex = -1;
    private String rebindAction = null;
    private String rebindMessage = "Нажми на строку, чтобы изменить сочетание Alt + буква.";

    private final List<TabGlyph> tabGlyphs = new ArrayList<>();
    private static String source = "all", mode = "safe", biome = "minecraft:plains";
    private static final String[] BIOME_IDS = {
            "minecraft:plains", "minecraft:sunflower_plains", "minecraft:forest", "minecraft:flower_forest",
            "minecraft:birch_forest", "minecraft:dark_forest", "minecraft:taiga", "minecraft:snowy_taiga",
            "minecraft:swamp", "minecraft:savanna", "minecraft:desert", "minecraft:jungle",
            "minecraft:sparse_jungle", "minecraft:meadow", "minecraft:cherry_grove", "minecraft:badlands",
            "minecraft:stony_peaks", "minecraft:snowy_slopes", "minecraft:river", "minecraft:beach",
            "minecraft:frozen_river", "minecraft:ocean"
    };
    private static String paintMask = PaintMask.SAME;
    private static String sourceMask = SourceBlockMask.EXCLUDE, targetMask = PaintMask.SAME;
    private record ToolMaterials(String mask, Set<String> blocks) { }
    private static final Map<String, ToolMaterials> toolMaterials = new java.util.HashMap<>();
    private static void rememberToolMaterials() {
        if (!tool.equals("biome_brush"))
            toolMaterials.put(tool, new ToolMaterials(targetMask, Set.copyOf(targetBlocks)));
    }
    private static void activateToolMaterials() {
        // The explicit brush uses paintBlock, the gradient brush uses gradientStops.
        // Every other tool chooses replacements automatically. Do not silently
        // inherit obsolete custom target masks saved by older editor releases.
        targetMask = ToolMaterialPolicy.defaultAutomaticMask(tool);
        targetBlocks.clear();
    }
    private static void syncToolMaterials() {
        send("terrainfx target-mask " + targetMask);
        send("terrainfx target-block clear");
        for (String id : targetBlocks) send("terrainfx target-block add " + id);
    }
    private static void saveToolMaterials() {
        rememberToolMaterials();
        savePreferences();
    }
    private static String rightPanel = "help", helpSearch = "all";
    private static int helpHue=155, helpSat=50, helpLight=50, helpColorWeight=65, helpVariation=35;
    private static int wheelStage=0, endHue=215, endSat=65, endLight=40;
    // RGB is authoritative for channel sliders; rounded HSV is only the picker representation.
    private static int helpRgb=HsvColor.rgb(helpHue,helpSat,helpLight);
    private static int endRgb=HsvColor.rgb(endHue,endSat,endLight);
    private int helpDrag=-1, selectedPreset=0;
    private int helpScroll=0;
    private static final int HELP_RECOMMENDATIONS=8;
    private static final int HELP_ROW=HsvPanelLayout.MATCH_ROW;
    private TextFieldWidget presetName;
    private String presetMessage="";
    private java.util.List<String> presetNames=java.util.List.of();
    private final java.util.List<HelpTip> helpTips=new java.util.ArrayList<>();
    private record RecentBlockWidget(ButtonWidget widget,String id) { }
    private final List<RecentBlockWidget> recentBlockWidgets=new ArrayList<>();
    private final List<CompactLabel> compactLabels = new ArrayList<>();
    private final List<ToolGlyph> toolGlyphs = new ArrayList<>();
    private record HelpTip(int x,int y,int w,int h,String description) { }
    private final GradientCandidateCache gradientCandidateCache = new GradientCandidateCache();
    private java.util.List<GradientHelp.Match> helpMatches=java.util.List.of();
    private String helpMatchesCacheKey="";
    // Exact eligible source captured by the HSV eyedropper. It stays pinned only
    // while the same color endpoint is active and its sampled RGB is unchanged.
    private String sampledHsvBlockId="";
    private int sampledHsvRgb=-1, sampledHsvStage=-1;

    private static boolean showGlazed;
    private static int gradientLimit = ru.gravityforest.terrainmorph.core.GradientLimit.DEFAULT;
    private static boolean gradientContinue = true;
    private static String gradientCurve = "linear";
    private static int gradientSoftness = 70;
    private static String rampSpace = "oklab";
    private static int rampSteps = 6, textureBias = 20;
    private String paletteNotice = "";
    private int[] idealPreviewCache = new int[0];
    private int previewStartRgb = -1, previewEndRgb = -1;
    private String previewSpace = "";
    private final GradientPaletteHistory paletteHistory = new GradientPaletteHistory(32);
    private static String gradientCategory = "stone";
    private static final List<String> gradientStops = new ArrayList<>(List.of(
            "minecraft:calcite", "minecraft:tuff", "minecraft:stone", "minecraft:deepslate", "minecraft:blackstone"));
    private static String rightFilter = "";
    private static boolean showOtherCategories = false;
    private static boolean paletteSettingsOpen = false;
    private static final List<Integer> gradientWeights = new ArrayList<>(List.of(20, 20, 20, 20, 20));
    private TextFieldWidget rightSearch;
    private List<String> blockResults = List.of();
    private int rightPage, stopScroll, activeStop=-1;
    private final Set<String> multiSelectedStops = new HashSet<>();
    private int stopReorderFrom = -1, stopReorderTo = -1;
    private int weightDrag = -1;
    private boolean softnessDrag;
    private boolean stopScrollbarDrag;
    private int stopTrackY, stopTrackH;
    private int visibleStopRows() {return Math.clamp((height-330)/31,2,Math.min(8,Math.max(2,gradientStops.size())));}
    private static final int STOP_ROW = 31;
    private int resultRows, gradientTop;
    private static final int ITEM_ROW = 20;
    private static boolean invertCamera = true;
    private static TextureColorMath.Statistic statistic = TextureColorMath.Statistic.MEDIAN;
    private static final Set<String> selected = new HashSet<>();
    private static String searchText = "";
    private int palettePage, listScroll;
    private TextFieldWidget search;
    private List<String> paletteEntries = List.of();
    private int sliderDrag = -1;
    private double lastWorldX = -1, lastWorldY = -1;
    private boolean cameraDrag;
    private double originalCursorX, originalCursorY;
    private boolean cursorCaptured;
    private long lastReachSync;
    private long lastFreeCameraFrame;
    private double lastCameraMouseX;
    private double lastCameraMouseY;
    private static final String[] CATEGORY_LABELS = {"◐", "✿", "▦", "≈", "♣", "♧", "▧"};
    private static final int ACCENT = EditorPalette.ACCENT;
    private static final int BOOK_GOLD = EditorPalette.BORDER;
    private static final int BOOK_PARCHMENT = EditorPalette.RAISED;
    private static final int BOOK_SHADOW = EditorPalette.SHADOW;
    private static final Map<String, Identifier> TOOL_ICONS = createToolIcons();
    private static final Identifier MASK_SOURCE_ICON = Identifier.of("terrainmorph", "textures/gui/tools/mask_source.png");
    private static final Identifier MASK_TARGET_ICON = Identifier.of("terrainmorph", "textures/gui/tools/mask_target.png");
    private static final int PANEL = EditorPalette.PANEL;
    private static final int PANEL_ALT = EditorPalette.PANEL_ALT;
    private static final int WHITE = EditorPalette.TEXT, MUTED = EditorPalette.MUTED;
    private static final int BORDER = EditorPalette.BORDER;
    private static final EditorChromeRenderer.Theme CHROME_THEME =
            new EditorChromeRenderer.Theme(PANEL_ALT, BOOK_GOLD, BOOK_PARCHMENT,
                    BOOK_SHADOW, WHITE, ACCENT, BORDER);

    private static Map<String, Identifier> createToolIcons() {
        java.util.HashMap<String, Identifier> icons = new java.util.HashMap<>();
        for (Tool[] list : new Tool[][] {BRUSHES, TONAL, COLOUR, MORPHOLOGY, SMOOTHING, NATURE}) {
            for (Tool item : list) {
                icons.put(item.id, Identifier.of("terrainmorph", "textures/gui/tools/" + item.id + ".png"));
            }
        }
        return java.util.Map.copyOf(icons);
    }

    public TerrainMorphScreen() { super(Text.literal("TerraIDE 0.7.73")); }
    public static String toolName() {
        for (Tool t : tools()) if (t.id.equals(tool)) return t.title;
        return tool;
    }
    public static int radius() { return radius; }
    public static String brushShape() { return brushShape; }
    public static int brushHeight() { return brushHeight; }
    public static int reach() { return reach; }
    public static boolean biomeMode() { return tool.equals("biome_brush"); }
    public static String biome() { return biome; }
    public static String mask() { return sourceMask; }
    public static int previewMinimumY() { return heightMaskEnabled ? natureMinY : Integer.MIN_VALUE; }
    public static int previewMaximumY() { return heightMaskEnabled ? natureMaxY : Integer.MAX_VALUE; }
    public static boolean previewHeightAllowed(int y) {
        return ru.gravityforest.terrainmorph.core.HeightRangeMask.allows(
                heightMaskEnabled, natureMinY, natureMaxY, y);
    }
    public static boolean acceptsPreviewBlock(String id) { return true; }
    public static boolean isGradientBrush() { return tool.equals("gradient_brush") && !biomeMode(); }
    public static boolean gradientHasTarget(String sourceId) {
        for (int i=0;i<gradientStops.size() && i<gradientWeights.size();i++) {
            if (gradientWeights.get(i)>0 && previewTargetAllowed(sourceId,gradientStops.get(i))) return true;
        }
        return false;
    }
    
    public static String previewKey() {
        return tool + ":" + biome + ":" + radius + ":" + brushShape + ":" + brushHeight + ":" + slope + ":" + strength + ":" + sourceMask + ":" + targetMask
                + ":" + sourceBlocks.hashCode() + ":" + targetBlocks.hashCode() + ":" + natureAngle + ":" + natureMoisture + ":" + naturePatch + ":" + natureDetail
                + ":" + heightMaskEnabled + ":" + natureMinY + ":" + natureMaxY + ":" + natureSeed + ":" + natureFeather
                + ":" + natureEnvironment + ":" + natureGeology
                + ":" + natureStrataThickness + ":" + natureStrataTilt + ":" + natureGrassMode + ":" + gradientStops
                + ":" + gradientWeights + ":" + worldPreviewMode + ":" + compareBefore;
    }
    public static boolean previewEnabled() { return !worldPreviewMode.equals("off") && !compareBefore; }
    public static boolean previewCoverage() { return worldPreviewMode.equals("coverage"); }
    public static String previewTool() { return tool; }
    public static String previewPaintBlockId() { return paintBlock; }
    public static int previewRelief() { return slope; }
    public static int previewPatch() { return naturePatch; }
    public static int previewSeed() { return natureSeed; }
    public static java.util.List<String> previewGradientStops() { return java.util.List.copyOf(gradientStops); }
    public static java.util.List<Integer> previewGradientWeights() { return java.util.List.copyOf(gradientWeights); }
    public static boolean previewSourceAllowed(String id) {
        return SourceBlockMask.allows(sourceMask,sourceBlocks,id);
    }
    public static boolean previewTargetAllowed(String oldId, String newId) {
        return ToolMaterialPolicy.allows(tool,targetMask,targetBlocks,oldId,newId);
    }
    public static String previewEnvironment() { return natureEnvironment; }
    public static String previewGeology() { return natureGeology; }
    public static NatureBrush.Options previewNatureOptions() {
        return new NatureBrush.Options(natureAngle,natureMoisture,naturePatch,natureDetail,strength,
                previewMinimumY(),previewMaximumY(),natureSeed,natureFeather,
                natureStrataThickness,natureStrataTilt,natureGrassMode);
    }
    public static int slope() { return slope; }



    private static Tool[] tools() { return ToolCatalog.forCategory(category); }

    private static Path prefPath() { return FabricLoader.getInstance().getConfigDir().resolve("terrainmorph/editor.properties"); }
    public static void loadPreferences() {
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
    private static int readSavedRgb(String saved,int fallback) {
        if(saved==null)return fallback;
        try {
            int rgb=Integer.parseInt(saved);
            return rgb>=0 && rgb<=0xFFFFFF?rgb:fallback;
        } catch(NumberFormatException ignored) {
            return fallback;
        }
    }

    public static void savePreferences() {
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
            Files.createDirectories(prefPath().getParent());
            try (java.io.Writer writer = Files.newBufferedWriter(prefPath())) { p.store(writer, "TerraIDE editor preferences"); }
        } catch (IOException exception) { System.err.println("TerrainMorph: cannot save settings: " + exception.getMessage()); }
    }
    public static void sync(MinecraftClient client) {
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
    private static void send(String command) { TerrainMorphClient.send(MinecraftClient.getInstance(), command); }
    private static void syncGradient() {
        send("terrainfx gradient limit " + gradientLimit);
        send("terrainfx gradient clear");
        for (String id : gradientStops) send("terrainfx gradient add " + id);
        send("terrainfx gradient mode " + (gradientContinue ? "continue" : "overwrite"));
        send("terrainfx gradient curve " + gradientCurve);
        send("terrainfx gradient softness " + gradientSoftness);
        send("terrainfx gradient category " + gradientCategory);
        sendGradientWeights();
    }
    private static void sendGradientWeights() {
        if (gradientStops.isEmpty() || gradientWeights.size()!=gradientStops.size()) return;
        send("terrainfx gradient weights " + gradientWeights.stream().map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(",")));
    }
    private void rememberPalette() {
        paletteHistory.remember(gradientStops, gradientWeights, gradientCategory);
    }
    private void undoPalette() {
        String restored = paletteHistory.undo(gradientStops, gradientWeights, gradientCategory);
        if (restored == null) {paletteNotice="Палитру пока нечего отменять";refresh();return;}
        gradientCategory=restored;
        activeStop=-1;stopScroll=0;
        updateGradient();
        paletteNotice="Отмена палитры (мир не изменён)";
    }
    private void redoPalette() {
        String restored = paletteHistory.redo(gradientStops, gradientWeights, gradientCategory);
        if (restored == null) {paletteNotice="Нет отменённых действий";refresh();return;}
        gradientCategory=restored;
        activeStop=-1;stopScroll=0;
        updateGradient();
        paletteNotice="Палитра восстановлена";
    }
    private int actualColor(String id) {
        Integer rgb=TexturePaletteAnalyzer.color(id);
        if(rgb!=null)return rgb;
        Identifier name=Identifier.tryParse(id);
        if(name!=null && Registries.BLOCK.containsId(name) && client!=null && client.world!=null)
            return Registries.BLOCK.get(name).getDefaultState().getMapColor(client.world,BlockPos.ORIGIN).color&0xFFFFFF;
        return 0x808080;
    }
    private PerceptualPalette.Sample sample(String id) {
        return new PerceptualPalette.Sample(id,actualColor(id),TexturePaletteAnalyzer.variation(id));
    }
    private List<PerceptualPalette.Sample> paletteSamples() {
        List<PerceptualPalette.Sample> found = new ArrayList<>();
        for (String id:gradientStops) found.add(sample(id));
        return found;
    }
    private void smartSortPalette() {
        if(gradientStops.size()<4) {paletteNotice="Для сортировки нужно 4+ блока";refresh();return;}
        List<String> sorted=PerceptualPalette.smoothOrder(gradientStops,paletteSamples(),textureBias);
        if(sorted.equals(gradientStops)){paletteNotice="Порядок уже оптимален";refresh();return;}
        rememberPalette();
        List<String> before=new ArrayList<>(gradientStops);
        List<Integer> previous=new ArrayList<>(gradientWeights);
        gradientStops.clear();gradientStops.addAll(sorted);
        gradientWeights.clear();for(String id:sorted)gradientWeights.add(previous.get(before.indexOf(id)));
        paletteNotice="Переупорядочено по воспринимаемому цвету";
        updateGradient();
    }
    private void equalPaletteWeights() {
        if(gradientStops.isEmpty())return;
        rememberPalette();
        gradientWeights.clear();
        for(String ignored:gradientStops)gradientWeights.add(1);
        normalizeWeights();paletteNotice="Доли выровнены до 100%";updateGradient();
    }
    private void autoPaletteRamp() {
        if(gradientStops.size()<2){paletteNotice="Нужны хотя бы 2 крайних блока";refresh();return;}
        String first=gradientStops.get(0), last=gradientStops.get(gradientStops.size()-1);
        List<PerceptualPalette.Sample> choices=new ArrayList<>();
        for(Block candidate:Registries.BLOCK) {
            if(!MaskBlockCatalog.catalogEligible(candidate,showGlazed))continue;
            String id=Registries.BLOCK.getId(candidate).toString();
            if(!previewTargetAllowed(first,id))continue;
            if(!showOtherCategories && !GradientCategories.matches(gradientCategory,id))continue;
            choices.add(sample(id));
        }
        List<String> suggested=PerceptualPalette.ramp(sample(first),sample(last),choices,rampSteps,rampSpace,textureBias);
        if(suggested.size()<3){paletteNotice="Недостаточно подходящих промежуточных блоков";refresh();return;}
        
        rememberPalette();gradientStops.clear();gradientStops.addAll(suggested);
        gradientWeights.clear();for(String ignored:suggested)gradientWeights.add(1);
        normalizeWeights();activeStop=-1;stopScroll=0;
        paletteNotice="Автопереход: "+suggested.size()+" целых блоков ("+rampSpace.toUpperCase(Locale.ROOT)+")";
        updateGradient();
    }
    private void sampleWorldBlock() {
        if(client==null || client.world==null || lastWorldX<0 || lastWorldY<0){
            paletteNotice="Сначала наведи мышь на блок в мире";refresh();return;
        }
        BlockHitResult hit=TerrainMorphClient.pickAtCursor(client,lastWorldX,lastWorldY,reach);
        if(hit==null){paletteNotice="Под курсором нет блока";refresh();return;}
        Block block=client.world.getBlockState(hit.getBlockPos()).getBlock();
        if(!MaskBlockCatalog.catalogEligible(block,showGlazed)){paletteNotice="Нужен полноценный кубический блок";refresh();return;}
        String id=Registries.BLOCK.getId(block).toString();
        if(gradientStops.contains(id)){paletteNotice="Этот блок уже есть в палитре";refresh();return;}
        
        activeStop=-1;addGradientStop(id);
        paletteNotice="Взят блок под курсором: "+blockLabel(id);refresh();
    }
    private int[] idealPreview(int startRgb, int endRgb, int width) {
        if(idealPreviewCache.length != width || previewStartRgb != startRgb || previewEndRgb != endRgb
                || !previewSpace.equals(rampSpace)) {
            idealPreviewCache=new int[Math.max(0,width)];
            previewStartRgb=startRgb;previewEndRgb=endRgb;previewSpace=rampSpace;
            for(int i=0;i<idealPreviewCache.length;i++)
                idealPreviewCache[i]=PerceptualPalette.interpolateRgb(startRgb,endRgb,
                        i/(double)Math.max(1,idealPreviewCache.length-1),rampSpace);
        }
        return idealPreviewCache;
    }
    private void updateGradient() { syncGradient(); refresh(); }
    private void normalizeWeights() {
        if (gradientWeights.size()!=gradientStops.size()) {
            gradientWeights.clear();for (int i=0;i<gradientStops.size();i++) gradientWeights.add(1);
        }
        List<Integer> normalized=GradientWeights.normalize(gradientStops,gradientWeights);
        gradientWeights.clear();gradientWeights.addAll(normalized);
    }
    private void addGradientStop(String id) {
        Identifier parsed = Identifier.tryParse(id);
        if (parsed == null || !Registries.BLOCK.containsId(parsed)
                || !MaskBlockCatalog.catalogEligible(Registries.BLOCK.get(parsed),showGlazed)) return;
        if (gradientStops.contains(id)) {
            
            gradientCategory=GradientCategories.infer(id);
            rememberToolMaterials(); category="Кисти"; tool="gradient_brush";activateToolMaterials();syncToolMaterials();
            send("terrainfx studio gradient_brush");syncInternalInfluence();updateGradient();return;
        }
        int addedIndex;
        boolean newlyAdded;
        rememberPalette();
        if (importMode.equals("replace") && activeStop>=0 && activeStop<gradientStops.size()) {
            addedIndex=activeStop;
            gradientStops.set(activeStop,id);
            activeStop=-1;
            newlyAdded=false;
        } else {
            if (gradientStops.size()>=gradientLimit) {
                paletteNotice="Лимит градиента: " + gradientLimit + ". Настройки TerraIDE → Палитра.";
                refresh();
                return;
            }
            gradientStops.add(id);gradientWeights.add(1);
            addedIndex=gradientStops.size()-1;
            newlyAdded=true;
        }
        gradientCategory=GradientCategories.infer(id);
        normalizeWeights();
        if(newlyAdded) {
            List<Integer> balanced=GradientWeights.set(gradientStops,gradientWeights,addedIndex,
                    Math.max(1,100/gradientStops.size()));
            gradientWeights.clear();gradientWeights.addAll(balanced);
        }
        rememberToolMaterials(); category="Кисти";tool="gradient_brush";activateToolMaterials();syncToolMaterials();
        send("terrainfx studio gradient_brush");syncInternalInfluence();updateGradient();
    }
    private void removeSelectedGradientStops() {
        if(multiSelectedStops.isEmpty())return;
        rememberPalette();
        for(int i=gradientStops.size()-1;i>=0;i--) {
            if(multiSelectedStops.contains(gradientStops.get(i))) {
                gradientStops.remove(i);gradientWeights.remove(i);
            }
        }
        multiSelectedStops.clear();
        activeStop=-1;normalizeWeights();
        paletteNotice="Выбранные ступени удалены";updateGradient();
    }
    private void removeGradientStop(int index) {
        if(index<0||index>=gradientStops.size())return;
        rememberPalette();
        gradientStops.remove(index);gradientWeights.remove(index);
        activeStop=-1;stopScroll=0;normalizeWeights();
        if(gradientStops.isEmpty()) {showOtherCategories=true;rightFilter="";rightPage=0;}
        updateGradient();
    }
    private void moveGradientStop(int i,int delta) {
        int to=i+delta;
        if(i<0||to<0||i>=gradientStops.size()||to>=gradientStops.size())return;
        rememberPalette();
        List<String> moved=GradientPalette.move(gradientStops,i,to);
        List<Integer> movedWeights=GradientPalette.move(gradientWeights,i,to);
        gradientStops.clear();gradientStops.addAll(moved);
        gradientWeights.clear();gradientWeights.addAll(movedWeights);
        updateGradient();
    }
    private void changeWeight(int index,double x) {
        if(index<0||index>=gradientStops.size())return;
        int percent=(int)Math.round(100*Math.clamp((x-(gradientPopupX()+25))/(double)Math.max(1,gradientPopupWidth()-97),0,1));
        List<Integer> weighted=GradientWeights.set(gradientStops,gradientWeights,index,percent);
        gradientWeights.clear();gradientWeights.addAll(weighted);
    }
    private void reverseGradient() {
        if(gradientStops.size()<2)return;rememberPalette();
        Collections.reverse(gradientStops);Collections.reverse(gradientWeights);updateGradient();
    }
    private void clearGradient() {
        if(gradientStops.isEmpty())return;rememberPalette();
        gradientStops.clear();gradientWeights.clear();stopScroll=0;activeStop=-1;
        gradientListScroll=0;
        multiSelectedStops.clear();
        showOtherCategories=true;rightFilter="";rightPage=0;
        updateGradient();
    }
    private void changeGradientCategoryAutomatically(String blockId) {
        String next=GradientCategories.infer(blockId);
        if(!next.equals(gradientCategory)) {
            gradientCategory=next;
            send("terrainfx gradient category "+gradientCategory);
        }
    }
    private void sortGradient() {
        if(gradientStops.size()<2)return;rememberPalette();
        MinecraftClient client = MinecraftClient.getInstance();
        List<String> oldStops=new ArrayList<>(gradientStops);
        List<Integer> oldWeights=new ArrayList<>(gradientWeights);
        gradientStops.sort(Comparator.comparingDouble(id -> {
            Integer c = TexturePaletteAnalyzer.color(id);
            if (c == null) {
                Identifier parsed = Identifier.tryParse(id);
                if (parsed != null && Registries.BLOCK.containsId(parsed) && client.world != null)
                    c = Registries.BLOCK.get(parsed).getDefaultState().getMapColor(client.world,
                            BlockPos.ORIGIN).color & 0xFFFFFF;
            }
            return -ColorScience.toLab(c == null ? 0x808080 : c).l();
        }));
        gradientWeights.clear();
        for(String id:gradientStops) gradientWeights.add(oldWeights.get(oldStops.indexOf(id)));
        updateGradient();
    }
    private ButtonWidget btn(String title, String help, int x, int y, int w, int h, Runnable onClick) {
        return coloredButton(title, help, x, y, w, h, false, onClick);
    }
    private ButtonWidget coloredButton(String title, String help, int x, int y, int w, int h,
                                       boolean warning, Runnable onClick) {
        
        ButtonWidget widget = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> onClick.run())
                .dimensions(x, y, w, h).build());
        if (buildingGradientModalButtons) gradientModalButtons.add(widget);
        boolean popupButton=gradientEditorOpen && x>=gradientPopupX() && x<gradientPopupX()+gradientPopupWidth();
        // Compact gradient checkboxes may sit immediately after the last slider.
        boolean gradientCheckbox=gradientTool() && y>=actionsY() && y<gradientPanelY();
        if (!popupButton && x>=toolX()-2 && x<toolX()+toolW()+2
                && (y<36 || y+h>historyTop()-3
                    || !gradientCheckbox && y>=parameterTop() && y<toolSectionTop()))
            widget.visible=false;
        compactLabels.add(new CompactLabel(widget, title, warning));
        
        
        helpTips.add(new HelpTip(x,y,w,h,ToolHelp.expandedHelp(title,help)));
        return widget;
    }

    private boolean gradientEnabled(String id) {
        int index=gradientStops.indexOf(id);
        return index>=0 && index<gradientWeights.size() && gradientWeights.get(index)>0
                && previewTargetAllowed(id,id);
    }
    private List<Integer> visibleStops() {
        List<Integer> indices=new ArrayList<>();
        for(int i=0;i<gradientStops.size();i++) {
            if(showOtherCategories || gradientStops.isEmpty() || GradientCategories.matches(gradientCategory,gradientStops.get(i))) indices.add(i);
        }
        return indices;
    }
    private int activeStopCount() {
        int count=0;for(String id:gradientStops) if(gradientEnabled(id)) count++;
        return count;
    }
    private int maxStopScroll() {return Math.max(0,visibleStops().size()-visibleStopRows());}
    private int stopListY() {return gradientTop+15;}
    private void updateStopScroll(double y) {
        int max = maxStopScroll();
        if (max == 0) {stopScroll=0;return;}
        int thumb = Math.max(15,(int)Math.round(stopTrackH*(visibleStopRows()/(double)Math.max(1,visibleStops().size()))));
        double fraction=Math.clamp((y-stopTrackY-thumb/2.0)/Math.max(1,stopTrackH-thumb),0.0,1.0);
        int next=(int)Math.round(fraction*max);
        if (next!=stopScroll) {stopScroll=next;refreshLayout();}
    }
    private void refresh() { savePreferences(); clearAndInit(); }
    
    private void refreshLayout() { clearAndInit(); }
    private void selectTool(Tool t) {
        if (NatureBrush.isNatureTool(tool)) rememberCurrentNatureProfile();
        tool = t.id;
        if (NatureBrush.isNatureTool(tool)) {
            applyStoredNatureProfile(tool);
            applyNatureDefaults();
            syncNatureProfile();
        }
        send("terrainfx studio " + tool);
        send("terrainfx falling-foundation " + (fallingFoundationTools.contains(tool)?"on":"off"));
        syncInternalInfluence();
        refresh();
    }
    private static int[] currentNatureProfile() {
        return new int[] {natureAngle,natureMoisture,naturePatch,natureDetail,natureMinY,natureMaxY,
                natureSeed,natureFeather,natureStrataThickness,natureStrataTilt};
    }
    private static void rememberCurrentNatureProfile() {
        if (NatureBrush.isNatureTool(tool)) natureProfiles.save(tool,currentNatureProfile());
    }
    private static void applyStoredNatureProfile(String id) {
        int[] safe = natureProfiles.load(id);
        if (safe == null) return;
        natureAngle=safe[0];natureMoisture=safe[1];naturePatch=safe[2];natureDetail=safe[3];
        natureSeed=safe[6];natureFeather=safe[7];
        natureStrataThickness=safe[8];natureStrataTilt=safe[9];
    }
    private void syncNatureProfile() {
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
    private void applyNatureDefaults() {
        
        
    }
    


    private void applyNatureQuickPreset(int selectedIndex) {
        if (!NatureBrush.isNatureTool(tool)) return;
        int[] profile = NatureSettingsProfile.applyQuickPreset(selectedIndex, currentNatureProfile());
        natureAngle=profile[0];natureMoisture=profile[1];naturePatch=profile[2];natureDetail=profile[3];
        natureSeed=profile[6];natureFeather=profile[7];
        natureStrataThickness=profile[8];natureStrataTilt=profile[9];
        rememberCurrentNatureProfile();
        
        
        syncNatureProfile();
    }

    private int pw() { return EditorLayout.rightWidth(width); }
    private int rx() { return EditorLayout.rightX(width); }
    private int gradientPopupWidth(){return Math.min(254,Math.max(178,width/4));}
    private int gradientPopupX(){return (width-gradientPopupWidth())/2;}
    private boolean insideGradientPopup(double mx,double my){
        return mx>=gradientPopupX()-4 && mx<gradientPopupX()+gradientPopupWidth()+4 && my>=5 && my<height-4;
    }
    private int rail() { return EditorLayout.railWidth(width); }
    private int listX() { return rail() + 3; }
    private int listW() { return EditorLayout.toolListWidth(width); }
    private int toolX() { return listX() + listW() + 5; }
    private int toolW() { return EditorLayout.toolWidth(width); }
    private int rightBottom() { return EditorLayout.rightBottom(height); }
    private static final Tool[][] ALL_TOOL_GROUPS=ToolCatalog.ALL_TOOL_GROUPS;
    private static final String[] ALL_TOOL_TITLES={"КИСТИ","ТОН","ЦВЕТ","МОРФОЛОГИЯ","СГЛАЖИВАНИЕ","ПРИРОДА"};
    
    private static final int TOOL_ICON_SIZE = 18, TOOL_ICON_STEP = 19, TOOL_GROUP_HEADER = 16;
    private static final int TOOL_ICON_COLUMNS = 3;
    private int listContentHeight() {
        int total=0;
        for(Tool[] group:ALL_TOOL_GROUPS)total+=TOOL_GROUP_HEADER + ((group.length+TOOL_ICON_COLUMNS-1)/TOOL_ICON_COLUMNS)*TOOL_ICON_STEP + 7;
        return total+9;
    }
    private int maxToolScroll() {return Math.max(0,listContentHeight()-(height-44));}
    private int toolListScroll=0, settingsScroll=0;
    private boolean toolScrollbarDrag=false, settingsScrollbarDrag=false;
    private boolean recentScrollbarDrag=false;
    private static int recentPage=0;
    private String optionMenuKind=null;
    private boolean gradientEditorOpen=false;
    private boolean weightDragInline;
    private int gradientListScroll;
    private boolean gradientAdvancedOpen;
    private boolean gradientHistoryExpanded;
    private static final int GRADIENT_INLINE_ROW = GradientPanelLayout.ROW_HEIGHT;
    private boolean gradientTool() { return tool.equals("gradient_brush") && !biomeMode(); }
    // A dedicated viewport avoids pushing the palette below the history on compact screens.
    private int gradientPanelY() { return actionsY()+35; }
    private int gradientRowsY() { return gradientPanelY()+49; }
    private int gradientInnerX() { return toolX()+5; }
    private int gradientInnerWidth() { return toolW()-14; }
    private int gradientRowsBottom() { return toolSectionBottom()-5; }
    private int gradientVisibleRows() {
        return GradientPanelLayout.visibleRows(gradientRowsY(),gradientRowsBottom(),GRADIENT_INLINE_ROW);
    }
    private int gradientEntryCount() { return gradientAdvancedOpen?10:gradientStops.size(); }
    private int maxGradientListScroll() {
        return GradientPanelLayout.maxScroll(gradientEntryCount(),gradientVisibleRows());
    }
    private void clampGradientListScroll() {
        gradientListScroll=Math.clamp(gradientListScroll,0,maxGradientListScroll());
    }
    private boolean overGradientList(double x,double y) {
        return gradientTool() && x>=toolX() && x<toolX()+toolW()
                && y>=gradientRowsY() && y<gradientRowsBottom();
    }
    private int historyRows() {
        return Math.clamp((height-historyTop()-36)/14,3,11);
    }
    private int historyTop() {
        int preferred=EditorPanelSizing.historyHeight(height,gradientTool(),gradientHistoryExpanded);
        int minimumTop=gradientTool() ? gradientRowsY()+GRADIENT_INLINE_ROW+12
                : parameterTop()+commonSliderCount()*SLIDER_ROW+35;
        return Math.min(height-65,Math.max(minimumTop,height-preferred));
    }
    private int gradientListRowY(int index) {return gradientRowsY()+(index-gradientListScroll)*GRADIENT_INLINE_ROW;}

    
    
    private final Set<ButtonWidget> gradientModalButtons = new java.util.LinkedHashSet<>();
    private boolean buildingGradientModalButtons;
    private boolean anyModalOpen() {
        return maskDialog != null || manualOpen || natureEnvironmentOpen
                || optionMenuKind != null || gradientEditorOpen;
    }
    private void lockBackgroundWidgets() {
        boolean modal = anyModalOpen();
        if (!modal) return;
        sliderDrag=-1;
        helpDrag=-1;
        toolScrollbarDrag=false;
        settingsScrollbarDrag=false;
        recentScrollbarDrag=false;
        ScreenModalGuard.lock(children(), maskDialog != null,
                optionMenuKind != null || manualOpen || natureEnvironmentOpen,
                gradientEditorOpen, maskSearch, presetName, gradientModalButtons);
    }
    private int optionMenuX, optionMenuY, optionMenuW;
    private record ToolListWidget(ButtonWidget widget,Tool item) { }
    private final List<ToolListWidget> visibleToolList=new ArrayList<>();
    private void addAllToolButtons() {
        visibleToolList.clear();
        int y=36-toolListScroll;
        for(int group=0;group<ALL_TOOL_GROUPS.length;group++) {
            y+=TOOL_GROUP_HEADER;
            String label=CATEGORIES[group];
            Tool[] items=ALL_TOOL_GROUPS[group];
            for(int index=0;index<items.length;index++) {
                Tool item=items[index];
                int iconGroupWidth=TOOL_ICON_SIZE+(TOOL_ICON_COLUMNS-1)*TOOL_ICON_STEP;
                int px=listX()+Math.max(3,(listW()-iconGroupWidth)/2)
                        +(index%TOOL_ICON_COLUMNS)*TOOL_ICON_STEP;
                int py=y+(index/TOOL_ICON_COLUMNS)*TOOL_ICON_STEP;
                if(py>=32 && py+TOOL_ICON_SIZE<=height-10) {
                    ButtonWidget widget=addDrawableChild(ButtonWidget.builder(Text.empty(), b -> selectFromList(label,item))
                            .dimensions(px,py,TOOL_ICON_SIZE,TOOL_ICON_SIZE).build());
                    visibleToolList.add(new ToolListWidget(widget,item));
                    Identifier icon=TOOL_ICONS.get(item.id);
                    if(icon!=null)toolGlyphs.add(new ToolGlyph(widget,item.id,icon));
                    helpTips.add(new HelpTip(px,py,TOOL_ICON_SIZE,TOOL_ICON_SIZE,
                            ToolHelp.expandedHelp(item.title,item.help)));
                }
            }
            y+=((items.length+TOOL_ICON_COLUMNS-1)/TOOL_ICON_COLUMNS)*TOOL_ICON_STEP+7;
        }
        
    }
    private void addMaskRailButton(String side,int x,int y,Identifier texture,String title,String description) {
        ButtonWidget widget=addDrawableChild(ButtonWidget.builder(Text.empty(), b -> openMaskDialog(side))
                .dimensions(x,y,TOOL_ICON_SIZE,TOOL_ICON_SIZE).build());
        toolGlyphs.add(new ToolGlyph(widget,"mask_"+side,texture));
        helpTips.add(new HelpTip(x,y,TOOL_ICON_SIZE,TOOL_ICON_SIZE,ToolHelp.expandedHelp(title,description)));
    }
    private void selectFromList(String label,Tool item) {
        rememberToolMaterials();
        if(NatureBrush.isNatureTool(tool))rememberCurrentNatureProfile();
        category=label;
        settingsScroll=0;
        if(NatureBrush.isNatureTool(item.id)){
            tool=item.id;applyStoredNatureProfile(tool);applyNatureDefaults();syncNatureProfile();
        } else tool=item.id;
        activateToolMaterials();
        if(!biomeMode()){
            syncToolMaterials();
            send("terrainfx studio "+tool);
            send("terrainfx falling-foundation "+(fallingFoundationTools.contains(tool)?"on":"off"));
            syncInternalInfluence();
        }
        refresh();
    }
    private int commonSliderCount() {
        return EditorToolLayout.commonSliderCount(tool,category,brushShape);
    }

    private String brushShapeLabel(){return switch(brushShape){
        case "oval"->"Овал";case "square"->"Квадрат";
        case "rectangle"->"Прямоугольник";case "diamond"->"Ромб";
        default->"Круг";
    };}
    private int toolSectionTop() {return parameterTop()+commonSliderCount()*SLIDER_ROW+6;}
    private int toolSectionBottom() {return historyTop()-9;}
    private int sliderY(int row) {
        return parameterTop()+row*SLIDER_ROW+(row>=commonSliderCount()?6:0);
    }
    private int settingsContentHeight() {return activeSliders().length*SLIDER_ROW+67;}
    private int maxSettingsScroll() {
        // Parameter controls should stay fully visible and use the free vertical
        // space in the left panel instead of creating a second tiny scrollbar.
        return 0;
    }
    private int settingsScrollbarTop() {return toolSectionTop()+9;}
    private int settingsScrollbarHeight() {return Math.max(12,toolSectionBottom()-settingsScrollbarTop());}
    private int listScrollbarTop() {return 35;}
    private int listScrollbarHeight() {return Math.max(24,height-47);}
    private void updateSettingsScroll(double mouseY) {
        int max=maxSettingsScroll();
        if(max==0){settingsScroll=0;return;}
        int track=settingsScrollbarHeight(),visible=Math.max(1,toolSectionBottom()-toolSectionTop());
        int thumb=Math.max(12,Math.min(track,(int)Math.round(track*visible/(double)(visible+max))));
        double factor=Math.clamp((mouseY-settingsScrollbarTop()-thumb/2.0)/Math.max(1.0,track-thumb),0.0,1.0);
        settingsScroll=(int)Math.round(max*factor);refreshLayout();
    }
    private void updateToolListScroll(double mouseY) {
        int max=maxToolScroll();
        if(max==0){toolListScroll=0;return;}
        int track=listScrollbarHeight(),visible=Math.max(1,height-44);
        int thumb=Math.max(12,Math.min(track,(int)Math.round(track*visible/(double)(visible+max))));
        double factor=Math.clamp((mouseY-listScrollbarTop()-thumb/2.0)/Math.max(1.0,track-thumb),0.0,1.0);
        toolListScroll=(int)Math.round(max*factor);refreshLayout();
    }
    private int recentVisibleCount() {return 4;}
    private int recentRowX() {return toolX()+4;}
    private int recentRowY() {return 60;}
    private int recentClearW() {return 18;}
    private int recentGap() {return 3;}
    private int recentItemsWidth() {return Math.max(40,toolW()-8);}
    private int recentCellWidth() {return Math.max(16,(recentItemsWidth()-recentGap()*(recentVisibleCount()-1))/recentVisibleCount());}
    private int recentTrackX() {return recentRowX();}
    private int recentTrackY() {return 79;}
    private int recentTrackW() {return recentItemsWidth();}
    private int maxRecentOffset() {return Math.max(0,RECENT_BLOCKS.size()-recentVisibleCount());}
    private void updateRecentScroll(double mouseX) {
        int max=maxRecentOffset();
        if(max==0){recentPage=0;return;}
        double factor=Math.clamp((mouseX-recentTrackX())/Math.max(1.0,recentTrackW()),0.0,1.0);
        recentPage=(int)Math.round(max*factor);refreshLayout();
    }
    private void openOptionMenu(String kind,int x,int y,int w){
        String[] choices=OptionMenuChoices.optionMenuLabels(kind);
        optionMenuKind=kind;
        optionMenuX=Math.clamp(x,4,Math.max(4,width-w-4));
        optionMenuY=Math.clamp(y,5,Math.max(5,height-choices.length*18-23));
        optionMenuW=Math.min(w,width-8);
        refreshLayout();
    }

    private void selectOptionMenu(int index){
        if(optionMenuKind==null)return;
        switch(optionMenuKind){
            case "harmony" -> {
                String[] values={"analog","complement","triad","split_complement","tetrad","monochrome"};
                harmony=values[Math.clamp(index,0,values.length-1)];
                send("terrainfx harmony "+harmony);
            }
            case "saturation_mode" -> {
                saturationMode=index==0?"more":"less";
                send("terrainfx saturation-mode "+saturationMode);
            }
            case "temperature_mode" -> {
                temperature=index==0?"warm":"cool";
                send("terrainfx temperature "+temperature);
            }
            case "temperature_light" -> {
                temperatureKeepLight=index==0;
                send("terrainfx temperature-light "+(temperatureKeepLight?"keep":"free"));
            }
            case "kernel_shape" -> {
                squareKernel=index==1;
                send("terrainfx kernel-shape "+(squareKernel?"square":"circle"));
            }
            case "brush_shape" -> {
                String[] shapes={"circle","oval","square","rectangle","diamond"};
                brushShape=shapes[Math.clamp(index,0,shapes.length-1)];
                send("terrainfx brush-shape "+brushShape);
            }
            case "source_mask_mode" -> {
                sourceMask=MaskModeOptions.modeForIndex(index);
                send("terrainfx source-mask " + sourceMask);
                savePreferences();
            }
            case "gradient_mode" -> {
                gradientContinue=index==0;
                send("terrainfx gradient mode "+(gradientContinue?"continue":"overwrite"));
            }
            case "gradient_curve" -> {
                String[] values={"linear","soft","ease_in","ease_out","ease_in_out"};
                gradientCurve=values[Math.clamp(index,0,values.length-1)];
                send("terrainfx gradient curve "+gradientCurve);
            }
            case "nature_preset" -> applyNatureQuickPreset(index);
            case "nature_geology" -> {
                natureGeology=GeologyProfile.MODES[Math.clamp(index,0,GeologyProfile.MODES.length-1)];
                send("terrainfx nature geology " + natureGeology);
            }
            case "biome_select" -> {
                int selectedIndex=Math.clamp(index,0,BIOME_IDS.length-1);
                biome=BIOME_IDS[selectedIndex];
            }
        }
        optionMenuKind=null;refresh();
    }
    private void addToolGlyphButton(Tool item,int ignored) { }
    private String shortToolLabel(String title) {
        String[] parts = title.split(" ");
        if (parts.length == 0) return "?";
        if (parts.length == 1) return textRenderer == null ? title.substring(0, Math.min(3, title.length())) : title;
        StringBuilder letters = new StringBuilder();
        for (String part : parts) if (!part.isBlank()) letters.append(part.charAt(0));
        return letters.substring(0, Math.min(3, letters.length())).toUpperCase(Locale.ROOT);
    }

    private void changeCategory(String label) {
        category = label;
        listScroll = 0;
        if (!label.equals("Биомы") && !label.equals("Маски")) {
            Tool[] list = tools();
            boolean found = false;
            for (Tool item : list) if (item.id.equals(tool)) { found = true; break; }
            if (!found && list.length > 0) {
                rememberToolMaterials();
                if (NatureBrush.isNatureTool(tool)) rememberCurrentNatureProfile();
                tool = list[0].id;
                activateToolMaterials();
                syncToolMaterials();
                if (category.equals("Природа")) { applyStoredNatureProfile(tool); applyNatureDefaults(); syncNatureProfile(); }
                send("terrainfx studio " + tool);syncInternalInfluence();
            }
        }
        refresh();
    }

    
    private void validateSavedGradient() {
        if (client == null || client.world == null) return;
        List<String> valid = new ArrayList<>();
        List<Integer> shares = new ArrayList<>();
        for (int i=0;i<gradientStops.size();i++) {
            String id=gradientStops.get(i);
            Identifier key=Identifier.tryParse(id);
            if(key!=null && Registries.BLOCK.containsId(key) && MaskBlockCatalog.catalogEligible(Registries.BLOCK.get(key),showGlazed)) {
                valid.add(id);
                shares.add(i<gradientWeights.size()?gradientWeights.get(i):1);
            }
        }
        if(valid.size()!=gradientStops.size()) {
            gradientStops.clear();gradientStops.addAll(valid);
            gradientWeights.clear();gradientWeights.addAll(GradientWeights.normalize(valid,shares));
            activeStop=-1;stopScroll=0;
        }
    }
    
    // Reinitializing the GUI on resize must not overwrite the user's fallback choice.
    private boolean gpuModeInitialized;

    @Override protected void init() {
        if (!gpuModeInitialized) {
            EditorWorldViewportTarget.setEnabled(client, true);
            gpuModeInitialized = true;
        }
        EditorFreeCamera.activate(client);
        lastFreeCameraFrame = 0;
        validateSavedGradient();
        settingsScroll=Math.clamp(settingsScroll,0,maxSettingsScroll());

        search = null;
        rightSearch=null;
        presetName=null;
        helpTips.clear();
        recentBlockWidgets.clear();
        gradientModalButtons.clear();
        compactLabels.clear();
        toolGlyphs.clear();
        tabGlyphs.clear();
        addAllToolButtons();
        {
            int shapeX=toolX()+4,shapeY=brushShapeButtonY();
            int shapeW=toolW()-10;
            ButtonWidget shapeButton=addDrawableChild(ButtonWidget.builder(Text.empty(),b->
                    openOptionMenu("brush_shape",shapeX,shapeY,shapeW)).dimensions(shapeX,shapeY,shapeW,18).build());
            compactLabels.add(new CompactLabel(shapeButton,"Форма: "+brushShapeLabel()+" ▾",false));
            helpTips.add(new HelpTip(shapeX,shapeY,shapeW,18,
                    "Форма мазка и подсветки: круг, овал, квадрат, прямоугольник, ромб. Второй радиус есть у овала и прямоугольника."));
        }
        if (biomeMode()) biomeWidgets();
        boolean natureSelection=category.equals("Природа") && !biomeMode();
        boolean environmentRelevant=NatureToolOptions.environmentRelevant(tool);
        // Only the single-block brush needs a material picker. The gradient
        // has its own palette; tonal, color, morphology, smoothing and nature
        // tools calculate replacement blocks from their own algorithms.
        if (natureSelection && environmentRelevant) {
            int x=toolX()+4, y=EditorToolLayout.NATURE_MATERIAL_ROW_Y, w=toolW()-10;
            ButtonWidget environmentButton=addDrawableChild(ButtonWidget.builder(Text.empty(),b->{
                natureEnvironmentOpen=true;refreshLayout();
            }).dimensions(x,y,w,19).build());
            compactLabels.add(new CompactLabel(environmentButton,"Материалы: "+NatureEnvironment.label(natureEnvironment)+" ▾",false));
            helpTips.add(new HelpTip(x,y,w,19,
                    "Какие блоки использовать. Авто — подбирать по биому мира; вручную — выбрать лес, тайгу, пустыню и другие наборы. Не меняет биом мира и рисунок покрытия."));
        } else if (natureSelection && NatureToolOptions.geologyRelevant(tool)) {
            int x=toolX()+4, y=EditorToolLayout.NATURE_MATERIAL_ROW_Y, w=toolW()-10;
            ButtonWidget geologyButton=addDrawableChild(ButtonWidget.builder(Text.empty(),b->
                    openOptionMenu("nature_geology",x,y,w)).dimensions(x,y,w,19).build());
            compactLabels.add(new CompactLabel(geologyButton,"Порода: "+GeologyProfile.label(natureGeology)+" ▾",false));
            helpTips.add(new HelpTip(x,y,w,19,
                    "Какие породы использовать: выбирает подходящие виды камня для скал и других природных инструментов. Не меняет рисунок покрытия."));
        } else if (ToolMaterialPolicy.hasExplicitBlockPicker(tool)) {
            int x=toolX()+4, y=41, w=toolW()-10;
            ButtonWidget currentBlock=addDrawableChild(ButtonWidget.builder(Text.empty(),b->openMaskDialog("paint"))
                    .dimensions(x,y,w,18).build());
            compactLabels.add(new CompactLabel(currentBlock,"    "+blockLabel(paintBlock),false));
            helpTips.add(new HelpTip(x,y,w,18,"Выбрать блок для обычной кисти."));
            // The recent blocks picker is meaningful only for the ordinary brush.
            int recentX=recentRowX();
            int cellWidth=recentCellWidth();
            List<String> recentItems=new ArrayList<>(RECENT_BLOCKS);
            recentPage=Math.clamp(recentPage,0,maxRecentOffset());
            for (int i=0;i<recentVisibleCount();i++) {
                int at=recentPage+i;
                if(at>=recentItems.size())break;
                String recentId=recentItems.get(at);
                int recentButtonX=recentX+i*(cellWidth+recentGap());
                ButtonWidget recentButton=addDrawableChild(ButtonWidget.builder(Text.empty(),b->{
                    paintBlock=recentId;rememberPaintBlock(recentId);
                    send("terrainfx paint-block "+recentId);savePreferences();refresh();
                }).dimensions(recentButtonX,recentRowY(),cellWidth,16).build());
                recentBlockWidgets.add(new RecentBlockWidget(recentButton,recentId));
                helpTips.add(new HelpTip(recentButtonX,recentRowY(),cellWidth,16,
                        "Недавний блок: "+blockLabel(recentId)+" · "+recentId));
            }
            if(maxRecentOffset()>0)helpTips.add(new HelpTip(recentTrackX(),recentTrackY()-2,recentTrackW(),8,
                    "Прокрути ползунок, чтобы посмотреть больше недавних блоков."));
        }
        if (natureSelection) {
            int x = toolX()+4, y = EditorToolLayout.NATURE_LOOK_ROW_Y, w = toolW()-10;
            String look = NatureSettingsProfile.currentLookLabel(currentNatureProfile());
            ButtonWidget lookButton = addDrawableChild(ButtonWidget.builder(Text.empty(),b->
                    openOptionMenu("nature_preset",x,y,w)).dimensions(x,y,w,18).build());
            compactLabels.add(new CompactLabel(lookButton,"Рисунок: "+look+" ▾",false));
            helpTips.add(new HelpTip(x,y,w,18,
                    "Как распределить материалы: влажность, размер пятен, детализация и плавность переходов. " +
                    "Не переключает материал, среду, породу, маски или инструмент. " +
                    "После ручной настройки ползунков показывается «Свой»."));
        }
        int bx = toolX();
        int w = toolW() - 4;
        int actions = actionsY();
        // Gradient palette editor is integrated into the scrolling left tool settings.
        
        
        
        if (category.equals("Цвет") && tool.equals("harmony")) {
            btn("Гармония: " + harmonyName(),
                    "Список цветовых схем в виде столбика: аналоговая, комплементарная, триада и другие.",
                    bx, actions + 21, w, 18, () -> openOptionMenu("harmony",bx,actions + 21,w));
        }
        if (category.equals("Цвет") && tool.equals("saturation")) {
            btn("Направление: " + (saturationMode.equals("more") ? "+ насыщеннее" : "− менее насыщенно"),
                    "Открыть список направления насыщенности в виде столбика.",
                    bx,actions+21,w,18,()->openOptionMenu("saturation_mode",bx,actions+21,w));
        }
        if (category.equals("Цвет") && tool.equals("temperature")) {
            btn("Температура: " + (temperature.equals("warm") ? "теплее" : "холоднее"),
                    "Открыть список направления температуры.",
                    bx, actions + 21, w, 18, () -> openOptionMenu("temperature_mode",bx,actions + 21,w));
            btn("Светлота: "+(temperatureKeepLight?"сохранить":"разрешить сдвиг"),
                    "Открыть список режима светлоты.",
                    bx,actions+42,w,18,()->openOptionMenu("temperature_light",bx,actions+42,w));
        }
        if (category.equals("Природа") && !biomeMode()) {
            if(tool.equals("nature_grass")) {
                btn("Покров: " + (natureGrassMode.equals("mostly")?"густой":"обычный"),
                        "Переключить естественный и преимущественно травяной покров. На отвесных скалах траву не создаёт.",
                        bx,actions+6,w,18,()->{
                            natureGrassMode=natureGrassMode.equals("mostly")?"natural":"mostly";
                            send("terrainfx nature grass-mode "+natureGrassMode);refresh();});
            }
        }
        if(isNeighborTool() && !tool.equals("blend_scatter")) {
            btn("Ядро: "+(squareKernel?"квадрат":"круг"),
                    "Открыть список формы ядра: круг или квадрат.",
                    bx,actions+21,w,18,()->openOptionMenu("kernel_shape",bx,actions+21,w));
        }
        if(!biomeMode()) {
            boolean internalRelevant=ToolSliderCatalog.usesNeighbourSamples(tool);
            int foundationOffset=category.equals("Природа")?(tool.equals("nature_grass")?30:6):
                    tool.equals("temperature")?66:
                    tool.equals("gradient_brush")?1:
                    isNeighborTool() || tool.equals("saturation") || tool.equals("harmony")?46:16;
            int internalY=actions+foundationOffset;
            if(internalRelevant && internalY>=toolSectionTop() && internalY+17<=toolSectionBottom()) {
                boolean enabled=internalInfluenceTools.contains(tool);
                btn((enabled?"☑ ":"☐ ")+"Внутр. блоки влияют",
                    "Выключено: фильтр получает цвета только открытых поверхностных блоков. " +
                    "Включено: погребённые под поверхностью блоки могут участвовать в вычислении цвета/морфологии, " +
                    "но сами не перекрашиваются. Для кистей без фильтра соседей эффект может быть незаметен. " +
                    "Настройка отдельная для каждого инструмента.",
                    bx,internalY,w,16,()->{
                        if(!internalInfluenceTools.add(tool))internalInfluenceTools.remove(tool);
                        syncInternalInfluence();
                        savePreferences();refresh();
                    });
            }
            int foundationY=internalY+(internalRelevant?17:0);
            if(foundationY>=toolSectionTop() && foundationY+17<=toolSectionBottom()) {
                boolean enabled=fallingFoundationTools.contains(tool);
                btn((enabled?"☑ ":"☐ ")+"Опора для сыпучих",
                    "Выключено: песок, гравий и другие падающие блоки без опоры не ставятся. Включено: при необходимости в воздухе под всем столбом песка или гравия создаётся одна прочная опора. Это меняет форму рельефа; оба блока попадают в одну отмену Ctrl+Z. Настройка отдельная для каждой кисти.",
                    bx,foundationY,w,16,()->{
                        if(!fallingFoundationTools.add(tool))fallingFoundationTools.remove(tool);
                        send("terrainfx falling-foundation "+(fallingFoundationTools.contains(tool)?"on":"off"));
                        savePreferences();refresh();
                    });
            }
        }
        for(int i=0;i<activeSliders().length;i++) {
            int parameter=activeSliders()[i],y=sliderY(i);
            if(y>=parameterTop() && y+SLIDER_ROW<historyTop()-5
                    && (i<commonSliderCount() || y>=toolSectionTop() && y+SLIDER_ROW<=toolSectionBottom()))
                helpTips.add(new HelpTip(sliderLeft(),y,sliderWidth(),SLIDER_ROW,detailedSliderHelp(parameter)));
        }
        
        ButtonWidget settingsGear=addDrawableChild(ButtonWidget.builder(Text.empty(),b->{manualOpen=true;manualPage=0;refreshLayout();})
                .dimensions(toolX()+toolW()-24,7,19,19).build());
        toolGlyphs.add(new ToolGlyph(settingsGear,"settings_gear",Identifier.of("terrainmorph","textures/gui/tools/settings_gear.png")));
        helpTips.add(new HelpTip(toolX()+toolW()-24,7,19,19,"Настройки TerraIDE: клавиши, справка и новая вкладка «Коррекция цвета»."));
        int clearX=toolX()+toolW()-27, clearY=historyTop()+8;
        ButtonWidget clearOps=addDrawableChild(ButtonWidget.builder(Text.empty(),b->{
            TerrainMorphClient.finishBeforeHistory();send("terrainfx clear-history");
        }).dimensions(clearX,clearY,20,18).build());
        compactLabels.add(new CompactLabel(clearOps,"×",false));
        helpTips.add(new HelpTip(clearX,clearY,20,18,"Очистить всю историю редактирования (Ctrl+Z/Y после этого будут недоступны). Мир не меняется."));
        if(gradientTool()) {
            int toggleX=toolX()+toolW()-46;
            ButtonWidget historyToggle=addDrawableChild(ButtonWidget.builder(Text.empty(),b->{
                gradientHistoryExpanded=!gradientHistoryExpanded;
                gradientListScroll=0;
                refreshLayout();
            }).dimensions(toggleX,historyTop()+8,17,18).build());
            compactLabels.add(new CompactLabel(historyToggle,gradientHistoryExpanded?"▴":"▾",false));
            helpTips.add(new HelpTip(toggleX,historyTop()+8,17,18,
                    gradientHistoryExpanded?"Свернуть историю и увеличить список градиента":"Показать полную историю"));
        }
        rightWidgets();
        inlineGradientWidgets();
        // The old full-screen gradient popup is retired; its controls live on the left.
        lockBackgroundWidgets();
    }



    private String maskShort(String value){
        return switch(value){case "custom"->"свои";case "same"->"сем.";case "all"->"все";default->value;};
    }
    
    private void rightWidgets() {
        int x=rx(),w=pw();
        if(!rightPanel.equals("help")&&!rightPanel.equals("masks"))rightPanel="help";
        String[] modes={"help", "masks"};
        String[] iconNames={"harmony", "mask_source"};
        String[] labels={"HSV · подбор", "Маска по блокам"};
        int tabSize=21, tabSpacing=4;
        int tabsStart=x+(w-modes.length*tabSize-(modes.length-1)*tabSpacing)/2;
        for(int i=0;i<modes.length;i++){
            String target=modes[i];int posX=tabsStart+i*(tabSize+tabSpacing);
            ButtonWidget widget=addDrawableChild(ButtonWidget.builder(Text.empty(),b->{rightPanel=target;refresh();})
                    .dimensions(posX,8,tabSize,tabSize).build());
            helpTips.add(new HelpTip(posX,8,tabSize,tabSize,labels[i]));
            tabGlyphs.add(new TabGlyph(widget,Identifier.of("terrainmorph","textures/gui/tools/"+iconNames[i]+".png"),target));
        }
        if(rightPanel.equals("masks")){maskRightWidgets();return;}
        if(rightPanel.equals("help")){helpWidgets();return;}

        if(rightPanel.equals("settings")){settingsWidgets();return;}
        
    }
    /** Compact, independently scrollable gradient palette below both checkboxes. */
    private void inlineGradientWidgets() {
        if(!gradientTool())return;
        clampGradientListScroll();
        // Use exactly the same bounds for widgets, hit-testing and rendering.
        int x=gradientInnerX(),w=gradientInnerWidth();
        int head=gradientPanelY();
        // The full-palette clear action remains visible with expanded palettes.
        int clearX=x+w-19;
        btn("×","Очистить все блоки градиента (можно отменить Ctrl+Alt+Z)",
                clearX,head,18,18,()->{clearGradient();gradientListScroll=0;});
        String gradientSwitchLabel=gradientAdvancedOpen?"‹ Список":"Параметры ▾";
        int buttonY=head+19;
        int half=EditorTextFit.firstButtonWidth(w,4,"+ Блок",gradientSwitchLabel,
                label->textRenderer.getWidth(EditorFont.body(label)));
        btn("+ Блок","Выбрать блок для градиента",x,buttonY,half,16,
                ()->openMaskDialog("gradient"));
        btn(gradientSwitchLabel,
                "Переключить список материалов и параметры градиента",
                x+half+4,buttonY,w-half-4,16,()->{
                    gradientAdvancedOpen=!gradientAdvancedOpen;
                    gradientListScroll=0;refreshLayout();
                });
        int visible=gradientVisibleRows();
        for(int row=0;row<visible;row++){
            final int index=gradientListScroll+row;
            if(index>=gradientEntryCount())break;
            int y=gradientListRowY(index);
            if(y<gradientRowsY() || y+GRADIENT_INLINE_ROW>gradientRowsBottom())break;
            if(gradientAdvancedOpen){
                switch(index){
                    case 0 -> btn("Мазок: "+(gradientContinue?"вдоль пути":"от центра"),
                            "Вдоль пути: весь градиент распределён по длине мазка. От центра: внутри каждого отпечатка.",
                            x,y,w,17,()->{
                                gradientContinue=!gradientContinue;
                                send("terrainfx gradient mode "+(gradientContinue?"continue":"overwrite"));
                                savePreferences();refreshLayout();
                            });
                    case 1 -> btn("Кривая: "+bezierLabel()+" ▾",
                            "Профиль продвижения по ступеням",x,y,w,17,
                            ()->openOptionMenu("gradient_curve",x,y,w));
                    case 2 -> btn("Плавность: "+gradientSoftness+"%",
                            "Ширина перехода между соседними материалами",x,y,w,17,()->{
                                gradientSoftness=(gradientSoftness+25)%125;
                                send("terrainfx gradient softness "+gradientSoftness);
                                savePreferences();refreshLayout();
                            });
                    case 3 -> btn("Равные доли","Сделать доли одинаковыми",x,y,w,17,this::equalPaletteWeights);
                    case 4 -> btn("Сортировать по цвету","Выровнять порядок близких цветов",x,y,w,17,this::smartSortPalette);
                    case 5 -> btn("Обратить порядок","Поменять начало и конец",x,y,w,17,this::reverseGradient);
                    case 6 -> btn("Отменить палитру","Отменить последнее изменение списка",x,y,w,17,this::undoPalette);
                    case 7 -> btn("Вернуть палитру","Повторить отменённое изменение",x,y,w,17,this::redoPalette);
                    case 8 -> btn("Импорт: "+importModeTitle(),
                            "Заменить палитру, добавить или смешать при импорте HSV",x,y,w,17,()->{
                                cycleImportMode();savePreferences();refreshLayout();
                            });
                    case 9 -> btn("Новый переход","Начать новую область градиента без очистки блоков",x,y,w,17,
                            ()->send("terrainfx gradient new"));
                    default -> { }
                }
                continue;
            }
            int controlWidth=GradientPanelLayout.CONTROL_WIDTH;
            int controlsX=GradientPanelLayout.controlsX(x,w);
            int rowButtonY=y+GradientPanelLayout.CONTROL_OFFSET_Y;
            btn("↑","Переместить "+blockLabel(gradientStops.get(index))+" выше",
                    controlsX,rowButtonY,controlWidth,GradientPanelLayout.CONTROL_HEIGHT,()->moveGradientStop(index,-1));
            btn("↓","Переместить "+blockLabel(gradientStops.get(index))+" ниже",
                    controlsX+controlWidth+1,rowButtonY,controlWidth,GradientPanelLayout.CONTROL_HEIGHT,()->moveGradientStop(index,1));
            btn("×","Удалить только "+blockLabel(gradientStops.get(index)),
                    controlsX+2*(controlWidth+1),rowButtonY,controlWidth,GradientPanelLayout.CONTROL_HEIGHT,
                    ()->{removeGradientStop(index);clampGradientListScroll();});
            helpTips.add(new HelpTip(x+1,y,Math.max(12,controlsX-x-2),GRADIENT_INLINE_ROW,
                    blockLabel(gradientStops.get(index))+" — "+gradientWeights.get(index)+"%. " +
                    "Нажми полосу доли или перетащи её для изменения процента."));
        }
    }
    private boolean gradientInlineBarHit(double mx,double my) {
        if(!overGradientList(mx,my) || gradientAdvancedOpen)return false;
        int row=(int)(my-gradientRowsY())/GRADIENT_INLINE_ROW;
        int index=gradientListScroll+row;
        if(index<0 || index>=gradientStops.size())return false;
        int y=gradientListRowY(index);
        if(!GradientPanelLayout.hitsWeightTrack(y,my))return false;
        int barX=GradientPanelLayout.barX(toolX());
        int barW=GradientPanelLayout.barWidth(toolW());
        if(mx<barX || mx>=barX+barW)return false;
        rememberPalette();weightDrag=index;weightDragInline=true;
        changeWeightInline(index,mx);
        return true;
    }
    private void changeWeightInline(int index,double mouseX) {
        if(index<0||index>=gradientStops.size())return;
        int x=GradientPanelLayout.barX(toolX());
        int w=GradientPanelLayout.barWidth(toolW());
        int percent=(int)Math.round(100*Math.clamp((mouseX-x)/(double)w,0,1));
        List<Integer> adjusted=GradientWeights.set(gradientStops,gradientWeights,index,percent);
        gradientWeights.clear();gradientWeights.addAll(adjusted);
    }

    private void gradientPopupWidgets(){
        if(!gradientEditorOpen)return;
        int x=gradientPopupX(),w=gradientPopupWidth();
        btn("×", "Закрыть редактор градиента",x+w-27,11,21,18,()->{gradientEditorOpen=false;optionMenuKind=null;refreshLayout();});
        
        btn("+ Выбрать блок", "Открыть поиск всех пригодных блоков, добавить выбранный в градиент.",
                x+6,35,w-12,18,()->openMaskDialog("gradient"));
        presetNames=PresetLibrary.names();
        presetName=new TextFieldWidget(textRenderer,x+6,57,w-57,17,Text.literal("Имя пресета"));
        presetName.setMaxLength(64);addDrawableChild(presetName);
        btn("Сохр.","Сохранить полный пресет с текущими настройками.",x+w-49,57,43,17,()->{
            try {String name=presetName.getText();savePreferences();PresetLibrary.save(name,prefPath());presetMessage="Сохранено: "+name;refresh();}
            catch(Exception ex){presetMessage="Ошибка: "+ex.getMessage();}
        });
        String preset=presetNames.isEmpty()?"Нет пресета":presetNames.get(Math.floorMod(selectedPreset,presetNames.size()));
        btn("◀", "Предыдущий пресет", x+6,78,22,17,()->{selectedPreset=Math.max(0,selectedPreset-1);refresh();});
        btn(preset,"Загрузить пресет: "+preset,x+31,78,w-85,17,()->{
            if(presetNames.isEmpty())return;
            try {PresetLibrary.load(preset,prefPath());loadPreferences();sync(MinecraftClient.getInstance());presetMessage="Загружено: "+preset;refresh();}
            catch(Exception ex){presetMessage="Ошибка: "+ex.getMessage();}
        });
        btn("▶","Следующий пресет",x+w-51,78,21,17,()->{selectedPreset=Math.min(presetNames.size()-1,selectedPreset+1);refresh();});
        btn("×","Удалить пресет: "+preset,x+w-27,78,21,17,()->{
            if(presetNames.isEmpty())return;
            try{PresetLibrary.delete(preset);selectedPreset=0;refresh();}catch(Exception ex){presetMessage="Ошибка: "+ex.getMessage();}
        });
        
        gradientTop=99;
        stopScroll=Math.clamp(stopScroll,0,maxStopScroll());
        stopTrackY=stopListY();
        stopTrackH=visibleStopRows()*STOP_ROW-2;
        List<Integer> indices=visibleStops();
        for(int j=0;j<visibleStopRows();j++) {
            int visible=stopScroll+j;
            if(visible>=indices.size())break;
            int index=indices.get(visible);
            String id=gradientStops.get(index);
            int sy=stopListY()+j*STOP_ROW;
            helpTips.add(new HelpTip(x+6,sy,19,18,"Перетащи иконку вверх/вниз. Ctrl+клик — выбрать несколько, Delete — удалить."));
            boolean inactive=!gradientEnabled(id);
            coloredButton((activeStop==index?"▶ ":"")+blockLabel(id),
                    "Активная ступень: "+id+". Клик для выбора ступени, затем можно заменить её через каталог.",
                    x+25,sy,w-92,19,inactive,()->{activeStop=activeStop==index?-1:index;refresh();});
            btn("↑","Выше",x+w-65,sy,17,18,()->moveGradientStop(index,-1));
            btn("↓","Ниже",x+w-46,sy,17,18,()->moveGradientStop(index,1));
            btn("×","Удалить блок",x+w-27,sy,17,18,()->removeGradientStop(index));
        }
        int y=stopListY()+visibleStopRows()*STOP_ROW+4;
        int half=(w-15)/2;
        btn("По светлоте", "Сортировка по светлоте OKLab",x+6,y,half,17,this::sortGradient);
        btn("Обратить", "Поменять порядок ступеней",x+9+half,y,w-15-half,17,this::reverseGradient);
        btn(gradientContinue?"✓ Продолжение":"□ Продолжение",
                "Открыть список режима мазка: продолжение или перекрытие.",
                x+6,y+21,w-12,17,()->openOptionMenu("gradient_mode",x+6,y+21,w-12));
        btn("Кривая: "+bezierLabel(),"Открыть список профилей перехода между цветовыми ступенями.",x+6,y+42,w-12,17,()->
                openOptionMenu("gradient_curve",x+6,y+42,w-12));
        btn("Новая обл.","Создать новый рисунок градиента, не удаляя блоки",x+6,y+63,half,17,()->send("terrainfx gradient new"));
        btn("Очистить", "Очистить палитру",x+9+half,y+63,w-15-half,17,this::clearGradient);
        
        helpTips.add(new HelpTip(x+7,gradientPreviewY(),w-14,19,
                "Сверху доли реальных блоков. Снизу — идеальный непрерывный цветовой переход для сравнения."));
     }

    private boolean gradientExtraRow() {return false;}
    private int gradientPreviewY() {return stopListY()+visibleStopRows()*STOP_ROW+113;}
    private int gradientSoftnessY() {return stopListY()+visibleStopRows()*STOP_ROW+88;}
    private void updateGradientSoftness(double mouseX) {
        gradientSoftness = (int)Math.round(100 * Math.clamp((mouseX - gradientPopupX() - 10) / (gradientPopupWidth() - 20.0), 0.0, 1.0));
    }

    private static final String[] IMPORT_MODES={"append","replace","merge","sort"};
    private String importModeTitle() {
        return switch(importMode) {
            case "replace" -> "Заменить";
            case "merge" -> "Смешать";
            case "sort" -> "Добавить+порядок";
            default -> "Добавить";
        };
    }
    private void cycleImportMode() {
        int index=java.util.Arrays.asList(IMPORT_MODES).indexOf(importMode);
        importMode=IMPORT_MODES[(index+1)%IMPORT_MODES.length];
        paletteNotice="Импорт: "+importModeTitle();
    }
    private void toggleWorldComparison() {
        if(worldPreviewMode.equals("off")) {
            worldPreviewMode="colors";
            compareBefore=false; 
        } else compareBefore=!compareBefore;
        savePreferences();refresh();
    }

    private void cycleWorldPreview() {
        worldPreviewMode=switch(worldPreviewMode) {
            case "off" -> "colors";
            case "colors" -> "coverage";
            default -> "off";
        };
        compareBefore=false;
        savePreferences();refresh();
    }

    private void previewWidgets() {
        int x=rx(),w=pw();
        btn("Поверхность: "+switch(previewTerrain) {
                case "cliff" -> "скала";
                case "shore" -> "берег";
                default -> "лесная земля";
            },"Моделирование распределения цветов на 2D-макете. Не изменяет мир и не показывает реальные грани текстуры.",
                x+7,53,w-14,21,()->{previewTerrain=switch(previewTerrain){
                    case "ground"->"cliff";case "cliff"->"shore";default->"ground";};refresh();});
        btn("Размер пятен: "+previewPatchSize+" б.",
                "Размер больших цветовых пятен; предпросмотр использует реальные цвета материалов, но не меняет параметры кисти.",
                x+7,80,w-14,21,()->{previewPatchSize=previewPatchSize>=32?4:previewPatchSize+4;refresh();});
        btn("Взять палитру участка (Alt+B)",
                "Считывает блоки и их доли из квадрата 7×7 около последней точки прицеливания. Только существующие полноценные кубы; мир не меняется.",
                x+7,275,w-14,23,this::sampleNearbyPalette);
        int half=(w-22)/2;
        btn("Равные доли", "Распределить глобальные 100% поровну между ступенями.",
                x+7,307,half,21,this::equalPaletteWeights);
        btn("Порядок ΔOK", "Сортировка по восприятию цвета; крайние ступени сохраняются.",
                x+12+half,307,half,21,this::smartSortPalette);
        btn("Управление цветом", "Открыть настройки коррекции цветов через шестерёнку редактора.",
                x+7,342,w-14,21,()->{manualOpen=true;manualPage=6;refreshLayout();});
        if(height>475) {
            btn("На рельефе: " + switch(worldPreviewMode) {
                    case "colors" -> "цвета";
                    case "coverage" -> "маска";
                    default -> "выкл";
                },"3D-подсветка видимых граней: приближённые ожидаемые цвета или покрытие."
                        + " Не изменяет блоки и ограничена 256 гранями на кисть. Alt+O.",
                    x+7,370,w-14,22,this::cycleWorldPreview);
            btn("Сравнение: " + (compareBefore?"ДО (оригинал)":"ПОСЛЕ (предпросмотр)"),
                    "Показать оригинальную поверхность без цветовой подсветки или вернуть цветовую подсветку."
                        + " Alt+J. Мир не меняется.",
                    x+7,398,w-14,22,this::toggleWorldComparison);
        }
    }
    
    private void drawPalettePatchPreview(DrawContext context) {
        int x=rx()+8,y=123,w=pw()-16;
        drawFittedReadableText(context,tool.equals("gradient_brush")
                ? "ГРАДИЕНТ ВДОЛЬ МАЗКА" : "ПРЕДПРОСМОТР ПАЛИТРЫ",
                x,y-11,w,ACCENT,0.90f);
        context.fill(x-1,y-1,x+w+1,y+143,BORDER);
        context.fill(x,y,x+w,y+142,PANEL_ALT);
        if(gradientStops.isEmpty()) {
            drawScaledReadableText(context,textRenderer.trimToWidth("Нет блоков. Открой градиент.",Math.max(30,w-10)),x+5,y+12,WHITE,0.86f);
            return;
        }
        boolean gradientSweep=gradientTool() && gradientStops.size()==gradientWeights.size();
        if(gradientSweep) {
            drawFittedReadableText(context,"ПЕРЕХОД ВДОЛЬ МАЗКА",x+5,y+6,w-10,ACCENT,0.83f);
            drawGradientMaterialRibbon(context,x+5,y+23,w-10,26);
            drawFittedReadableText(context,"НАЧАЛО",x+5,y+54,w/3,MUTED,0.77f);
            drawFittedReadableText(context,"КОНЕЦ",x+w-47,y+54,42,MUTED,0.77f);
            drawFittedReadableText(context,"МАТЕРИАЛЫ В ПОРЯДКЕ",x+5,y+68,w-10,MUTED,0.79f);
            int shown=Math.min(8,gradientStops.size());
            for(int i=0;i<shown;i++) {
                int cellW=(w-12)/4;
                int xx=x+6+(i%4)*cellW,yy=y+83+(i/4)*28;
                int color=0xFF000000|actualColor(gradientStops.get(i));
                context.fill(xx,yy,xx+cellW-3,yy+14,color);
                drawFittedReadableText(context,(i+1)+" · "+gradientWeights.get(i)+"%",
                        xx,yy+15,cellW-4,WHITE,0.65f);
            }
            if(gradientStops.size()>8)drawFittedReadableText(context,
                    "+ ещё "+(gradientStops.size()-8)+" в списке слева",
                    x+5,y+140,w-10,MUTED,0.75f);
        } else {
            int cols=Math.max(8,w/10),rows=13;
            int cellW=Math.max(1,w/cols),cellH=10;
            int[] colors=patchColors(cols,rows);
            for(int row=0;row<rows;row++)for(int col=0;col<cols;col++) {
                int left=x+col*cellW,top=y+4+row*cellH;
                int right=col==cols-1?x+w:x+(col+1)*cellW;
                context.fill(left,top,right,top+cellH,colors[row*cols+col]);
            }
        }
        
        
        if(height>485) {
            drawReadableText(context,textRenderer,"3D: "+(worldPreviewMode.equals("off")?"выкл":
                    compareBefore?"оригинал":worldPreviewMode.equals("coverage")?"маска":"цвет")
                    +" • "+BrushOverlayRenderer.predictedSurfaceCount()+" граней",x,y+326,ACCENT);
            drawReadableText(context,textRenderer,"Оценка • Природа / градиент",x,y+340,MUTED);
            if(!paletteNotice.isBlank()) {
                String notice=paletteNotice;
                if(textRenderer.getWidth(notice)>w)
                    notice=textRenderer.trimToWidth(notice,Math.max(8,w-textRenderer.getWidth("…")))+"…";
                drawReadableText(context,textRenderer,notice,x,y+354,ACCENT);
            }
        }
        if(height>y+448 && !gradientStops.isEmpty()) {
            int graphTop=y+382;
            drawFittedReadableText(context,"РАСПРЕДЕЛЕНИЕ ВДОЛЬ МАЗКА",x,graphTop,w,ACCENT,0.83f);
            drawGradientMaterialRibbon(context,x,graphTop+17,w,20);
            drawFittedReadableText(context,"0%",x,graphTop+43,w/3,MUTED,0.80f);
            drawFittedReadableText(context,"50%",x+w/2-11,graphTop+43,w/3,MUTED,0.80f);
            drawFittedReadableText(context,"100%",x+w-42,graphTop+43,42,MUTED,0.80f);
        }
    }
    
    private void sampleNearbyPalette() {
        if(client==null || client.world==null || lastWorldX<0 || lastWorldY<0) {
            paletteNotice="Наведи курсор на участок мира";refresh();return;
        }
        BlockHitResult hit=TerrainMorphClient.pickAtCursor(client,lastWorldX,lastWorldY,reach);
        if(hit==null) {paletteNotice="Нет поверхности под курсором";refresh();return;}
        net.minecraft.util.math.Direction.Axis axis=hit.getSide().getAxis();
        java.util.Map<String,Integer> counted=new java.util.HashMap<>();
        for(int a=-3;a<=3;a++)for(int b=-3;b<=3;b++) {
            BlockPos pos=switch(axis) {
                case X -> hit.getBlockPos().add(0,a,b);
                case Z -> hit.getBlockPos().add(a,b,0);
                default -> hit.getBlockPos().add(a,0,b);
            };
            if(!client.world.isChunkLoaded(pos))continue;
            Block block=client.world.getBlockState(pos).getBlock();
            if(!MaskBlockCatalog.catalogEligible(block,showGlazed))continue;
            String id=Registries.BLOCK.getId(block).toString();
            counted.merge(id,1,Integer::sum);
        }
        List<String> imported=counted.entrySet().stream()
                .sorted(java.util.Map.Entry.<String,Integer>comparingByValue().reversed()
                        .thenComparing(java.util.Map.Entry::getKey))
                .limit(12).map(java.util.Map.Entry::getKey).toList();
        if(imported.isEmpty()) {paletteNotice="В радиусе нет подходящих кубических блоков";refresh();return;}
        rememberPalette();
        GradientImport.Result result=GradientImport.importStops(gradientStops,gradientWeights,
                imported,importMode,gradientLimit);
        gradientStops.clear();gradientStops.addAll(result.stops());
        gradientWeights.clear();gradientWeights.addAll(result.weights());
        
        
        List<Integer> observedWeights=ru.gravityforest.terrainmorph.core.PaletteComposition.blend(
                gradientStops,gradientWeights,counted,importMode);
        gradientWeights.clear();gradientWeights.addAll(observedWeights);
        if("sort".equals(importMode) && gradientStops.size()>=4) {
            List<String> sorted=PerceptualPalette.smoothOrder(gradientStops,paletteSamples(),textureBias);
            List<String> previous=new ArrayList<>(gradientStops);
            List<Integer> shares=new ArrayList<>(gradientWeights);
            gradientStops.clear();gradientStops.addAll(sorted);
            gradientWeights.clear();for(String id:sorted)gradientWeights.add(shares.get(previous.indexOf(id)));
        }
        if(!gradientStops.isEmpty())gradientCategory=GradientCategories.infer(gradientStops.get(0));
        normalizeWeights();syncGradient();
        paletteNotice="Участок: "+result.added()+" новых, "+imported.size()+" материалов; доли учтены";
        rightPanel="help";refresh();
    }
    private void settingsWidgets() {
        int x=rx(),w=pw();
        btn("Палитра: "+mode,"Выбор безопасных/натуральных/пользовательских блоков."
                ,x+6,52,w-12,18,()->{mode=switch(mode){case "safe"->"natural";case "natural"->"custom";default->"safe";};send("terrainfx palette mode "+mode);refresh();});
        btn("Цвет текстур: "+(statistic==TextureColorMath.Statistic.MEDIAN?"медиана":"среднее"),
                "Вычисление цвета PNG; после смены метода требуется пересчёт.",x+6,74,w-12,18,()->{
            statistic=statistic==TextureColorMath.Statistic.MEDIAN?TextureColorMath.Statistic.MEAN:TextureColorMath.Statistic.MEDIAN;refresh();});
        btn("Пересчитать текстуры","Запустить фоновый анализ ресурсов текущей сборки.",x+6,97,w-12,18,()->{helpMatchesCacheKey="";TexturePaletteAnalyzer.scan(MinecraftClient.getInstance(),statistic);});
        btn("Переход: "+(showGlazed?"с керамикой":"без керамики"),
                "Глазурованная керамика скрыта по умолчанию.",x+6,120,w-12,18,()->{showGlazed=!showGlazed;refresh();});
        int flightControlHalf = (w - 15) / 2;
        btn("WASD: " + cameraFlySpeed,
                "Базовая скорость полёта (блоков/с). Ctrl — ×3, Space/Shift — ×1,5. Нажмите для изменения (5–120).",
                x+6,145,flightControlHalf,18,()->{
                    cameraFlySpeed = cameraFlySpeed >= 120 ? 12 : Math.min(120, cameraFlySpeed + 12);
                    savePreferences();refresh();
                });
        btn("Колесо: " + cameraStep,
                "Шаг перемещения к точке курсора при прокрутке в мире. Независимо от WASD.",
                x+9+flightControlHalf,145,w-15-flightControlHalf,18,()->{
                    cameraStep=cameraStep==20?1:Math.min(20,cameraStep+1);refresh();
                });

        btn("Модель: "+rampSpace.toUpperCase(Locale.ROOT),
                "OKLab: равномерная светлота и визуальная дистанция. OKLCH: кратчайший путь по тону с сохранением цветности. Промежуточный цвет округляется до существующего кубического блока.",
                x+6,170,w-12,19,()->{rampSpace=rampSpace.equals("oklab")?"oklch":"oklab";refresh();});
        btn("Ступеней: "+rampSteps,
                "Число блоков в автоматически созданном переходе, включая два выбранных крайних блока.",
                x+6,193,w-12,19,()->{rampSteps=switch(rampSteps){case 4->6;case 6->8;case 8->12;default->4;};refresh();});
        btn("Фактура: "+textureBias+"%",
                "Вес сходства неоднородности текстуры при автоподборе и умной сортировке. 0% — только OKLab. 60% — цвет и фактура; цвет остаётся приоритетом.",
                x+6,216,w-12,19,()->{textureBias=textureBias>=60?0:textureBias+15;refresh();});
        btn("Автопереход: края",
                "Сохраняет первый и последний блок; заменяет промежуточные на подходящие полноценные блоки из материалов текущего инструмента. Отмена — Ctrl+Alt+Z.",
                x+6,239,w-12,19,this::autoPaletteRamp);
        btn("Умный порядок ΔOK",
                "Минимизирует суммарные резкие переходы между соседними цветами в OKLab, учитывая фактуру. Первый и последний блок остаются на месте.",
                x+6,262,w-12,19,this::smartSortPalette);
        btn("Равные доли: 100%",
                "Распределяет глобальные 100% равномерно между всеми выбранными блоками. Не редактирует мир.",
                x+6,285,w-12,19,this::equalPaletteWeights);
        int half=(w-15)/2;
        btn("↶ Палитра", "Ctrl+Alt+Z — отменить изменение палитры, отдельно от истории блоков.",
                x+6,308,half,19,this::undoPalette);
        btn("Палитра ↷", "Ctrl+Alt+Y — вернуть изменение палитры.",
                x+9+half,308,w-15-half,19,this::redoPalette);
        btn("Взять блок (B)",
                "Наведи курсор на поверхность мира, затем нажми B. Подбирается настоящий полный блок без изменений мира.",
                x+6,331,w-12,19,this::sampleWorldBlock);
        if(!gradientStops.isEmpty()) {
            PerceptualPalette.Audit report=auditPalette();
            helpTips.add(new HelpTip(x+6,356,w-12,24,"Качество перехода: "+report.verdict()
                    +". Максимальное расстояние соседей ΔOK="+String.format(Locale.ROOT,"%.3f",report.largestJump())
                    +"; похожих пар: "+report.nearDuplicates()+". Это эвристика по текстурному цвету, а не гарантия результата в мире."));
        }
    }
    
    private boolean sampleHsvAt(double x,double y) {
        if(client==null || client.world==null) {
            paletteNotice="Нет загруженного мира";return false;
        }
        BlockHitResult hit=TerrainMorphClient.pickAtCursor(client,x,y,reach);
        if(hit==null || !client.world.isChunkLoaded(hit.getBlockPos())) {
            paletteNotice="Выбери видимую грань блока";return false;
        }
        net.minecraft.block.BlockState state=client.world.getBlockState(hit.getBlockPos());
        String id=Registries.BLOCK.getId(state.getBlock()).toString();
        Integer rgb=TexturePaletteAnalyzer.color(id,hit.getSide());
        if(rgb==null)rgb=state.getMapColor(client.world,hit.getBlockPos()).color&0xFFFFFF;
        if(rgb==null) {paletteNotice="Не удалось определить цвет блока";return false;}
        setPickedRgb(rgb);
        boolean eligible=MaskBlockCatalog.catalogEligible(state.getBlock(),showGlazed);
        sampledHsvBlockId=eligible ? id : "";
        sampledHsvRgb=chosenHelpRgb();
        sampledHsvStage=wheelStage;
        helpMatchesCacheKey="";
        helpScroll=0;
        paletteNotice=eligible
                ? "Пипетка: "+blockLabel(id)+" — первый в рекомендациях"
                : "Пипетка: взят цвет "+blockLabel(id)+" (неполный или служебный блок нельзя добавить в градиент)";
        hsvEyedropperActive=false;
        return true;
    }
    private int chosenHelpRgb() {return wheelStage==0?helpRgb:endRgb;}
    private int firstHelpRgb() {return helpRgb;}
    private int secondHelpRgb() {return endRgb;}
    private boolean helpCandidate(String id) {
        if(helpSearch.equals("all"))return true;
        if(helpSearch.equals("natural"))return
                GradientCategories.matches("stone",id) || GradientCategories.matches("soil",id)
                || GradientCategories.matches("sand",id) || GradientCategories.matches("mud",id)
                || GradientCategories.matches("moss",id) || GradientCategories.matches("leaves",id)
                || GradientCategories.matches("wood",id);
        // "Only current mask" refers to the source blocks users can edit.
        return SourceBlockMask.allows(sourceMask,sourceBlocks,id);
    }
    private java.util.List<GradientHelp.Sample> eligibleGradientSamples(MinecraftClient current) {
        java.util.List<GradientHelp.Sample> candidates=new java.util.ArrayList<>();
        // Stable candidate colors are independent of the RGB cursor.
        for(Block block:Registries.BLOCK) {
            if(!MaskBlockCatalog.catalogEligible(block,showGlazed))continue;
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

    private java.util.List<GradientHelp.Match> matchesFor(int rgb, int limit) {
        MinecraftClient current=MinecraftClient.getInstance();
        GradientCandidateCache.Key candidateKey = new GradientCandidateCache.Key(
                helpSearch, sourceMask, sourceBlocks, showGlazed, TexturePaletteAnalyzer.revision());
        java.util.List<GradientHelp.Sample> candidates=gradientCandidateCache.resolve(
                candidateKey,current.world,()->eligibleGradientSamples(current));
        GradientHelp.Sample sampled=null;
        if(!sampledHsvBlockId.isBlank() && wheelStage==sampledHsvStage && rgb==sampledHsvRgb) {
            // The picked material is kept even if the current automatic category
            // (such as "natural") would normally filter it out.
            sampled=new GradientHelp.Sample(sampledHsvBlockId,sampledHsvRgb,
                    TexturePaletteAnalyzer.variation(sampledHsvBlockId));
        }
        return GradientHelp.rankWithPinned(rgb,helpVariation/100.0,helpColorWeight,
                candidates,sampled,limit);
    }
    private int helpListTop() { return HsvPanelLayout.matchesY(rgbY()); }
    private int helpColumns() {
        return HsvPanelLayout.columns(height,helpListTop(),pw(),helpMatches.size());
    }
    private int helpVisibleRows() {
        return HsvPanelLayout.visibleMatches(height,helpListTop(),helpColumns(),helpMatches.size());
    }
    private int helpCellX(int index) {
        return HsvPanelLayout.cellX(rx(),pw(),helpColumns(),index);
    }
    private int helpCellY(int index) {
        return HsvPanelLayout.cellY(helpListTop(),helpColumns(),index);
    }
    private int maxHelpScroll() {
        return HsvPanelLayout.maximumScroll(helpMatches.size(),helpVisibleRows());
    }
    private void helpWidgets() {
        int x=rx(),w=pw();
        
        String cacheKey=chosenHelpRgb()+":"+helpVariation+":"+helpColorWeight+":"+helpSearch+
                ":"+sourceMask+":"+sourceBlocks.hashCode()+":"+showGlazed+
                ":"+sampledHsvBlockId+":"+sampledHsvRgb+":"+sampledHsvStage+":"+wheelStage+
                ":"+TexturePaletteAnalyzer.revision();
        if(!cacheKey.equals(helpMatchesCacheKey)){
            helpMatches=matchesFor(chosenHelpRgb(),HELP_RECOMMENDATIONS);
            helpMatchesCacheKey=cacheKey;
        }
        btn("Поиск: "+switch(helpSearch){
                    case "natural" -> "природные";
                    case "mask" -> "материалы кисти";
                    default -> "все безопасные";
                },
                "Все безопасные включают стекло, кораллы и необычные блоки. Природные: скалы, почва, песок, мох, дерево и листва. Нажми для смены фильтра.",
                x+6,53,w-12,21,()->{
                    helpSearch=switch(helpSearch){case "all"->"natural";case "natural"->"mask";default->"all";};
                    helpScroll=0;refresh();
                });
        // Always keep matches visible on this same page. There is no separate
        // recommendations screen: changing HSV simply refreshes this list.
        btn("Цвет: "+(wheelStage==0?"начальный":"конечный"),
                "Переключить цветовую точку. По двум точкам можно построить переход градиента.",
                x+6,79,w-12,20,()->{wheelStage=1-wheelStage;helpScroll=0;refresh();});
        btn(hsvEyedropperActive?"● Пипетка: выбери блок":"Пипетка HSV",
                "Выбери грань блока в мире. Если это полноценный блок, он станет первой рекомендацией; ещё семь будут подобраны по цвету и фактуре. Повторное нажатие или Esc отменяет выбор.",
                x+6,103,w-12,19,()->{
                    hsvEyedropperActive=!hsvEyedropperActive;
                    TerrainMorphClient.stopPaint();refresh();
                });
        int swatchX=HsvPanelLayout.paletteX(hsvX(),hsvSize());
        int swatchW=HsvPanelLayout.paletteWidth(pw(),hsvSize());
        int swatchY=HsvPanelLayout.palettePatchY(hsvY());
        int swatchH=HsvPanelLayout.palettePatchHeight(hsvSize());
        if(swatchW>=20) {
            String names = helpMatches.isEmpty()
                    ? "Нет текущих рекомендаций по HSV."
                    : "Рекомендованные материалы HSV-подбора: " + helpMatches.stream()
                        .map(match -> blockLabel(match.id()))
                        .limit(8)
                        .collect(java.util.stream.Collectors.joining(", "));
            helpTips.add(new HelpTip(swatchX,swatchY,swatchW,swatchH,names));
        }
        helpTips.add(new HelpTip(hsvX(),hsvY(),hsvSize(),hsvSize(),
                "HSV: насыщенность слева направо; яркость сверху вниз. Список найденных блоков расположен ниже ползунков."));
        helpTips.add(new HelpTip(hsvX(),hueY(),hsvSize(),12,
                "Hue — оттенок 0–359°. Перемещай маркер по цветной полосе."));
        for(int i=0;i<3;i++)helpTips.add(new HelpTip(hsvX(),HsvPanelLayout.rgbY(rgbY(),i)+10,pw()-22,11,
                "RGB-канал "+("RGB".charAt(i))+": числовое значение 0–255. RGB и HSV связаны."));
        for(int i=0;i<2;i++)helpTips.add(new HelpTip(hsvX(),HsvPanelLayout.textureY(rgbY(),i)+11,pw()-22,11,
                i==0?"Приоритет цвета: 100% — только цвет, 0% — только фактура."
                    :"Пестрота текстуры: 0% — почти однотонная; 100% — очень неоднородная. Подбирается характер текстуры, а не разброс мазка."));
        int headerY=HsvPanelLayout.matchesHeaderY(rgbY());
        int importWidth=Math.min(86,Math.max(57,w/3));
        btn("+ Все", "Добавить подходящие блоки в градиент. Режим импорта: "+importModeTitle(),
                x+w-importWidth-7,headerY,importWidth,18,this::importRecommendations);
        helpScroll=Math.clamp(helpScroll,0,maxHelpScroll());
        int columns=helpColumns();
        int cellWidth=HsvPanelLayout.cellWidth(w,columns);
        for(int slot=0;slot<helpVisibleRows();slot++) {
            int index=helpScroll+slot;
            if(index>=helpMatches.size())break;
            GradientHelp.Match match=helpMatches.get(index);
            String id=match.id();
            boolean added=gradientStops.contains(id);
            int bx=helpCellX(slot),by=helpCellY(slot);
            boolean sampled=id.equals(sampledHsvBlockId) && wheelStage==sampledHsvStage
                    && chosenHelpRgb()==sampledHsvRgb;
            btn("",(sampled?"ВЗЯТО ПИПЕТКОЙ · ":"ПОХОЖИЙ БЛОК · ")+blockLabel(id)
                    +(sampled?"":" · оценка похожести: "+Math.round((1-match.score())*100)+"%")
                    +". Нажми, чтобы "+(added?"выбрать уже добавленный блок":"добавить блок в градиент"),
                    bx,by,cellWidth,HELP_ROW-2,()->addGradientStop(id));
        }
    }

    private void changeHelp(int which,int value) {
        value=Math.clamp(value,0,100);
        switch(which){
            case 0 -> helpColorWeight=value;
            case 1 -> {if(wheelStage==0)helpSat=value;else endSat=value;syncPickedRgbFromHsv();}
            case 2 -> {if(wheelStage==0)helpLight=value;else endLight=value;syncPickedRgbFromHsv();}
            case 3 -> helpVariation=value;
        }
    }
    private void importRecommendations() {
        // What users see in the right-hand recommendation cards / pixel preview
        // is exactly what "+ Все" imports, for both initial and final HSV colors.
        java.util.List<String> additions=new java.util.ArrayList<>();
        boolean replacePalette="replace".equals(importMode);
        for(GradientHelp.Match match:helpMatches)
            if((replacePalette || !gradientStops.contains(match.id()))
                    && !additions.contains(match.id())) additions.add(match.id());
        if(!additions.isEmpty())rememberPalette();
        if(!additions.isEmpty()) {
            GradientImport.Result result=GradientImport.importStops(gradientStops,gradientWeights,
                    additions,importMode,gradientLimit);
            gradientStops.clear();gradientStops.addAll(result.stops());
            gradientWeights.clear();gradientWeights.addAll(result.weights());
            activeStop=-1;
            // Similarity ranking is not necessarily a smooth gradient order.
            if(("sort".equals(importMode) || "replace".equals(importMode))
                    && gradientStops.size()>=4) {
                List<String> sorted=PerceptualPalette.smoothOrder(gradientStops,paletteSamples(),textureBias);
                List<String> previous=new ArrayList<>(gradientStops);
                List<Integer> weights=new ArrayList<>(gradientWeights);
                gradientStops.clear();gradientStops.addAll(sorted);
                gradientWeights.clear();for(String id:sorted)gradientWeights.add(weights.get(previous.indexOf(id)));
            }
        }
        if(!additions.isEmpty()) {
            
            
            
            gradientCategory=GradientCategories.infer(additions.get(0));
            normalizeWeights();
            rememberToolMaterials(); category="Кисти";tool="gradient_brush";activateToolMaterials();syncToolMaterials();
            send("terrainfx studio gradient_brush");syncInternalInfluence();syncGradient();
        }
        rememberToolMaterials();category="Кисти";tool="gradient_brush";
        activateToolMaterials();syncToolMaterials();gradientEditorOpen=false;helpScroll=0;
        settingsScroll=0;
        gradientListScroll=0;
        gradientAdvancedOpen=false;
        paletteNotice=additions.isEmpty()?"Новых подходящих блоков не найдено"
                :"Палитра: "+gradientStops.size()+" блоков. Список слева.";
        refresh();
    }
    private void presetWidgets() {
        int x=rx(),w=pw();
        presetNames=PresetLibrary.names();
        presetName=new TextFieldWidget(textRenderer,x+6,43,w-12,19,Text.literal("Имя пресета"));
        presetName.setMaxLength(64);addDrawableChild(presetName);
        btn("Сохранить текущие настройки","Полный JSON-пресет создаётся в config/terrainmorph/presets текущего профиля Modrinth.",
                x+6,67,w-12,22,()->{
                    try {String name=presetName.getText();savePreferences();PresetLibrary.save(name,prefPath());presetMessage="Сохранено: "+name;refresh();}
                    catch(Exception ex){presetMessage="Ошибка: "+ex.getMessage();}
                });
        for(int i=0;i<presetNames.size()&&i<7;i++) {
            final String name=presetNames.get(i);
            int y=101+i*33;
            String label=name.length()>23?name.substring(0,22)+"…":name;
            btn(label,"Загрузить полный пресет, восстановить маски, градиент и параметры кисти.",x+6,y,w-42,28,()->{
                try {PresetLibrary.load(name,prefPath());loadPreferences();sync(MinecraftClient.getInstance());presetMessage="Загружен: "+name;refresh();}
                catch(Exception ex){presetMessage="Ошибка: "+ex.getMessage();}
            });
            btn("×","Удалить JSON-файл пресета: "+name,x+w-31,y,25,28,()->{
                try {PresetLibrary.delete(name);presetMessage="Удалён: "+name;refresh();}
                catch(Exception ex){presetMessage="Ошибка: "+ex.getMessage();}
            });
        }
    }

    private static String bezierLabel() {
        return switch (gradientCurve) {
            case "soft" -> "плавный";
            case "ease_in" -> "ускорение";
            case "ease_out" -> "замедление";
            case "ease_in_out" -> "S-кривая";
            default -> "выкл";
        };
    }

    private void maskRightWidgets() {
        int x=rx(),w=pw();
        btn("Выбрать блоки маски", "Выбери блоки, на которых можно работать, либо которые нужно исключить. Это НЕ материалы замены.",
                x+7,73,w-14,24,()->openMaskDialog("source"));
        String currentMode=MaskModeOptions.buttonLabel(sourceMask);
        btn(currentMode,
                "Выбрать действие для отмеченных блоков: трогать только их или все блоки, кроме них. Пустой список не ограничивает рисование в обоих режимах.",
                x+7,MaskPageLayout.MODE_BUTTON_Y,w-14,MaskPageLayout.MODE_BUTTON_HEIGHT,
                ()->openOptionMenu("source_mask_mode",x+7,MaskPageLayout.MODE_BUTTON_Y,w-14));
        int clearX=x+w-31;
        int clearY=maskSelectedListTop()-3;
        btn("×", "Очистить весь список выбранных блоков маски. Рисование не изменяется, когда список пуст.",
                clearX,clearY,21,19,()->clearSourceBlocks());
        // The height button's label is drawn next to its checkbox, not under it.
        btn("",
                "Ограничение высоты Y для всех кистей. Выключено по умолчанию.",
                x+7,MaskPageLayout.HEIGHT_BUTTON_Y,w-14,MaskPageLayout.HEIGHT_BUTTON_HEIGHT,()->{
                    heightMaskEnabled=!heightMaskEnabled;
                    send("terrainfx height-mask "+(heightMaskEnabled ? 1 : 0));
                    savePreferences();refresh();
                });
        if(heightMaskEnabled) {
            helpTips.add(new HelpTip(x+7,MaskPageLayout.LOWER_LABEL_Y,w-14,35,
                    "Нижняя граница Y, включительно. Перетащи ползунок, чтобы изменить высоту."));
            helpTips.add(new HelpTip(x+7,MaskPageLayout.UPPER_LABEL_Y,w-14,35,
                    "Верхняя граница Y, включительно. Перетащи ползунок, чтобы изменить высоту."));
        }
    }
    private int heightMaskDrag=-1;
    private void updateHeightMaskSlider(int which,double mouseX) {
        int x=rx()+9, width=Math.max(20,pw()-18);
        double progress=Math.clamp((mouseX-x)/(double)width,0.0,1.0);
        int value=-64+(int)Math.round(progress*384.0);
        if(which==0) natureMinY=Math.min(value,natureMaxY);
        else natureMaxY=Math.max(value,natureMinY);
    }
    private void completeHeightMaskSlider() {
        if(heightMaskDrag<0)return;
        send("terrainfx nature min-y " + natureMinY);
        send("terrainfx nature max-y " + natureMaxY);
        savePreferences();
        heightMaskDrag=-1;
    }

    private List<String> maskSelectedEntries() {
        long revision=TexturePaletteAnalyzer.revision();
        if(selectedMaskRevision!=revision || !selectedMaskCache.equals(sourceBlocks)){
            selectedMaskSorted=sourceBlocks.stream()
                    .sorted(java.util.Comparator.comparing((String id)->blockLabel(id),String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(java.util.Comparator.naturalOrder())).toList();
            selectedMaskCache=Set.copyOf(sourceBlocks);selectedMaskRevision=revision;
        }
        return selectedMaskSorted;
    }
    private int maskSelectedListTop() { return MaskPageLayout.selectedListTop(heightMaskEnabled); }
    private int maskSelectedListBottom() { return Math.max(maskSelectedListTop()+44, height-18); }
    private int maskSelectedListRows() { return MaskPageLayout.selectedListVisibleRows(maskSelectedListTop(), maskSelectedListBottom()); }
    private int maskSelectedMaxScroll() { return Math.max(0, maskSelectedEntries().size()-maskSelectedListRows()); }
    private void clampMaskSelectedScroll() { maskSelectedScroll=Math.clamp(maskSelectedScroll,0,maskSelectedMaxScroll()); }
    private boolean insideMaskSelectedList(double mouseX,double mouseY) {
        int x=rx()+8, w=Math.max(24,pw()-16);
        int top=maskSelectedListTop(), bottom=maskSelectedListBottom();
        return rightPanel.equals("masks") && mouseX>=x && mouseX<=x+w && mouseY>=top && mouseY<=bottom;
    }

    private static void setSourceMode(String mode) {
        sourceMask=mode;
        send("terrainfx source-mask " + mode);
        savePreferences();
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.currentScreen instanceof TerrainMorphScreen screen && screen.maskDialog==null)screen.refresh();
    }
    private static void clearSourceBlocks() {
        sourceBlocks.clear();send("terrainfx source-block clear");savePreferences();
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.currentScreen instanceof TerrainMorphScreen screen && screen.maskDialog==null) {
            screen.maskSelectedScroll=0;
            screen.refresh();
        }
    }
    private void openMaskDialog(String chosenMode) {
        TerrainMorphClient.stopPaint();releaseCameraCursor();
        maskDialog=chosenMode;maskDialogCategory="all";maskBatchNotice="";maskDialogScroll=0;maskScrollGrab=-1;
        hsvEyedropperActive=false;
        blockPickerCatalog.clear();
        maskSearch=new TextFieldWidget(textRenderer,maskModalX()+12,maskModalY()+41,maskModalW()-24,22,Text.literal("Поиск блока"));
        maskSearch.setMaxLength(65);
        maskSearch.setChangedListener(value->{maskDialogScroll=0;maskScrollGrab=-1;});
        addDrawableChild(maskSearch);
        setFocused(maskSearch);
        lockBackgroundWidgets();
    }
    private void closeMaskDialog() {
        maskDialog=null;maskDialogCategory=null;maskSearch=null;maskDialogScroll=0;maskScrollGrab=-1;blockPickerCatalog.clear();refresh();
    }
    private int maskModalW() {return Math.max(210,Math.min(520,width-24));}
    private int maskModalH() {return Math.max(190,Math.min(430,height-24));}
    private int maskModalX() {return (width-maskModalW())/2;}
    private int maskModalY() {return (height-maskModalH())/2;}
    private int maskColumns() {return maskModalW()<410?3:4;}
    private boolean maskGroupMode() {return "target".equals(maskDialog);}
    private int maskListTop() {return maskGroupMode()?156:"source".equals(maskDialog)?131:106;}
    private int maskRows() {return Math.max(1,(maskModalH()-maskListTop()-35)/49);}
    private List<String> maskBlockEntries() {
        String query=maskSearch==null?"":maskSearch.getText().trim().toLowerCase(Locale.ROOT);
        String group=maskGroupMode()?maskDialogCategory:"all";
        return blockPickerCatalog.search(group,query,showGlazed);
    }
    
    private void applyMaskGroup(boolean add) {
        if(!maskGroupMode() || "all".equals(maskDialogCategory)) {
            maskBatchNotice="Выбери конкретную категорию";return;
        }
        boolean sourceSide="source".equals(maskDialog);
        Set<String> chosen=sourceSide?sourceBlocks:targetBlocks;
        List<String> ids=blockPickerCatalog.group(maskDialogCategory,showGlazed);
        int changed=0;
        for(String id:ids) {
            if(add) {
                if(!chosen.contains(id) && chosen.size()<128){chosen.add(id);changed++;}
            } else if(chosen.remove(id))changed++;
        }
        if(add){if(sourceSide)sourceMask=PaintMask.CUSTOM;else targetMask=PaintMask.CUSTOM;}
        if(changed>0)send("terrainfx "+(sourceSide?"source":"target")+"-group "+(add?"add ":"remove ")+maskDialogCategory);
        if(add)send("terrainfx "+(sourceSide?"source":"target")+"-mask custom");
        // An empty custom destination set blocks every tool, often invisibly.
        if (!sourceSide && PaintMask.CUSTOM.equals(targetMask) && chosen.isEmpty()) {
            targetMask=PaintMask.ALL;
            send("terrainfx target-mask all");
        }
        maskBatchNotice=(add?"Добавлено: ":"Убрано: ")+changed+(chosen.size()>=128?" · предел 128":"");
        if (sourceSide) savePreferences(); else saveToolMaterials();
    }
    private int maskMaxScroll() { return maskScrollMetrics().maxScroll(); }
    private ru.gravityforest.terrainmorph.core.GridScrollbar maskScrollMetrics() {
        return ru.gravityforest.terrainmorph.core.GridScrollbar.of(
                maskBlockEntries().size(),maskColumns(),maskRows(),maskRows()*49-3,maskDialogScroll);
    }
    private int maskCellWidth() {return (maskModalW()-38)/maskColumns();}
    private int maskTrackX() {return maskModalX()+maskModalW()-21;}
    private int maskTrackY() {return maskModalY()+maskListTop();}
    private void dragMaskScroll(double mouseY) {
        var bar=maskScrollMetrics();
        maskDialogScroll=bar.scrollAt(mouseY-maskTrackY()-maskScrollGrab);
    }
    private boolean modalHit(double x,double y,int a,int b,int w,int h) {
        return x>=a && x<a+w && y>=b && y<b+h;
    }
    private boolean clickMaskDialog(Click click) {
        if(click.button()!=GLFW.GLFW_MOUSE_BUTTON_LEFT)return true;
        double mx=click.x(),my=click.y();
        int x=maskModalX(),y=maskModalY(),w=maskModalW(),h=maskModalH();
        if(!modalHit(mx,my,x,y,w,h)||modalHit(mx,my,x+w-35,y+8,25,24)){
            closeMaskDialog();return true;
        }
        if(maskSearch!=null && modalHit(mx,my,x+12,y+41,w-24,22)) {
            setFocused(maskSearch);
            maskSearch.setFocused(true);
            return maskSearch.mouseClicked(click,false);
        }
        if("paint".equals(maskDialog) && modalHit(mx,my,x+w-161,y+h-32,149,23)) {
            RECENT_BLOCKS.clear();recentPage=0;savePreferences();return true;
        }
        boolean selectingPaint="paint".equals(maskDialog)||"gradient".equals(maskDialog);
        boolean sourceSide="source".equals(maskDialog);
        Set<String> chosen=sourceSide?sourceBlocks:targetBlocks;
        String prefix=sourceSide?"source":"target";
        if(sourceSide) {
            int half=(w-28)/2;
            if(modalHit(mx,my,x+12,y+71,half,22)) {setSourceMode(SourceBlockMask.ONLY);return true;}
            if(modalHit(mx,my,x+16+half,y+71,half,22)) {setSourceMode(SourceBlockMask.EXCLUDE);return true;}
            if(modalHit(mx,my,x+12,y+101,w-24,22)) {clearSourceBlocks();return true;}
        }
        if(maskGroupMode()) {
            if(modalHit(mx,my,x+12,y+101,27,22)
                    || modalHit(mx,my,x+w-39,y+101,27,22)) {
                int step=mx<x+w/2?-1:1;
                int index=Math.floorMod(MaskBlockCategories.index(maskDialogCategory)+step,
                        MaskBlockCategories.IDS.length);
                maskDialogCategory=MaskBlockCategories.IDS[index];
                maskDialogScroll=0;maskScrollGrab=-1;maskBatchNotice="";
                return true;
            }
            int groupW=(w-28)/2;
            if(modalHit(mx,my,x+12,y+128,groupW,22)){applyMaskGroup(true);return true;}
            if(modalHit(mx,my,x+16+groupW,y+128,groupW,22)){applyMaskGroup(false);return true;}
        }
        var bar=maskScrollMetrics();
        if(modalHit(mx,my,maskTrackX()-2,maskTrackY(),12,bar.trackHeight())) {
            if(bar.maxScroll()>0) {
                int local=(int)(my-maskTrackY());
                maskScrollGrab=local>=bar.thumbTop() && local<bar.thumbTop()+bar.thumbHeight()
                        ? local-bar.thumbTop():bar.thumbHeight()/2;
                dragMaskScroll(my);
            }
            return true;
        }
        maskDialogScroll=Math.clamp(maskDialogScroll,0,bar.maxScroll());
        if(selectingPaint){
            int cols=maskColumns(),cellW=maskCellWidth();
            List<String> entries=maskBlockEntries();
            int first=maskDialogScroll*cols;
            for(int index=first;index<Math.min(entries.size(),first+maskRows()*cols);index++) {
                int local=index-first,cx=x+12+(local%cols)*cellW,cy=y+maskListTop()+(local/cols)*49;
                if(modalHit(mx,my,cx,cy,cellW-4,46)) {
                    if("gradient".equals(maskDialog)) addGradientStop(entries.get(index));
                    else {paintBlock=entries.get(index);rememberPaintBlock(paintBlock);
                        send("terrainfx paint-block "+paintBlock);savePreferences();}
                    closeMaskDialog();return true;
                }
            }
            return true;
        }
        int optionWidth=(w-34)/3;
        if(!sourceSide && modalHit(mx,my,x+12,y+71,optionWidth,22)) {
            
            targetMask=PaintMask.SAME;
            send("terrainfx target-mask same");
            saveToolMaterials();return true;
        }
        if(!sourceSide && modalHit(mx,my,x+16+optionWidth,y+71,optionWidth,22)) {
            targetMask=PaintMask.ALL;
            send("terrainfx target-mask all");
            saveToolMaterials();return true;
        }
        if(!sourceSide && modalHit(mx,my,x+20+optionWidth*2,y+71,optionWidth,22)) {
            chosen.clear();send("terrainfx "+prefix+"-block clear");
            if(!sourceSide) {
                // Clearing the list means unrestricted output, not a permanently
                // unpaintable empty custom material list.
                targetMask=PaintMask.ALL;
                send("terrainfx target-mask all");
                saveToolMaterials();
            } else savePreferences();
            return true;
        }
        int cols=maskColumns(), cellW=maskCellWidth();
        List<String> entries=maskBlockEntries();
        int first=maskDialogScroll*cols;
        for(int index=first;index<Math.min(entries.size(),first+maskRows()*cols);index++) {
            int local=index-first,cx=x+12+(local%cols)*cellW,cy=y+maskListTop()+(local/cols)*49;
            if(!modalHit(mx,my,cx,cy,cellW-4,46))continue;
            String id=entries.get(index);
            if(chosen.contains(id)){chosen.remove(id);send("terrainfx "+prefix+"-block remove "+id);}
            else if(chosen.size()<128){chosen.add(id);send("terrainfx "+prefix+"-block add "+id);}
            if (!sourceSide) {
                targetMask=chosen.isEmpty()?PaintMask.ALL:PaintMask.CUSTOM;
                send("terrainfx target-mask " + targetMask);
                saveToolMaterials();
            } else savePreferences();
            return true;
        }
        return true;
    }
    private void drawMaskDialog(DrawContext context) {
        int x=maskModalX(),y=maskModalY(),w=maskModalW(),h=maskModalH();
        context.fill(0,0,width,height,0xC600090B);
        context.fill(x,y,x+w,y+h,PANEL);
        context.fill(x,y,x+w,y+3,ACCENT);
        boolean sourceSide="source".equals(maskDialog);
        Set<String> chosen=sourceSide?sourceBlocks:targetBlocks;
        drawReadableText(context,textRenderer,"paint".equals(maskDialog)?"ВЫБОР БЛОКА ДЛЯ КИСТИ":"gradient".equals(maskDialog)?"ДОБАВИТЬ БЛОК В ГРАДИЕНТ":sourceSide?"МАСКА ПО БЛОКУ":"МАТЕРИАЛЫ: "+toolName(),x+12,y+13,WHITE);
        drawReadableText(context,textRenderer,"×",x+w-27,y+12,ACCENT);
        int optionWidth=(w-34)/3;
        String[] captions={sourceSide?"Все ист.":"Семейство","Все","Очистить"};
        if("paint".equals(maskDialog)||"gradient".equals(maskDialog))drawReadableText(context,textRenderer,"Только полные блоки · поиск и прокрутка",x+12,y+78,MUTED);
        else if(sourceSide) {
            int half=(w-28)/2;
            context.fill(x+12,y+71,x+12+half,y+93,PANEL_ALT);
            context.fill(x+16+half,y+71,x+16+half*2,y+93,PANEL_ALT);
            drawScaledReadableText(context,(sourceMask.equals(SourceBlockMask.ONLY)?"● ":"")+"Только на них",x+16,y+77,ACCENT,0.80f);
            drawScaledReadableText(context,(sourceMask.equals(SourceBlockMask.EXCLUDE)?"● ":"")+"Не трогать",x+20+half,y+77,ACCENT,0.80f);
            context.fill(x+12,y+101,x+w-12,y+123,PANEL_ALT);
            drawReadableText(context,textRenderer,"Очистить список блоков",x+18,y+107,WHITE);
        } else for(int i=0;i<3;i++) {
            int bx=x+12+i*(optionWidth+4);
            context.fill(bx,y+71,bx+optionWidth,y+93,PANEL_ALT);
            String caption=captions[i];
            int textX=bx+Math.max(3,(optionWidth-textRenderer.getWidth(caption))/2);
            drawReadableText(context,textRenderer,caption,textX,y+77,WHITE);
        }
        if(maskGroupMode()) {
            int groupW=(w-28)/2;
            context.fill(x+12,y+101,x+w-12,y+123,PANEL_ALT);
            drawReadableText(context,textRenderer,"‹",x+18,y+107,ACCENT);
            drawReadableText(context,textRenderer,"›",x+w-30,y+107,ACCENT);
            String groupLabel=MaskBlockCategories.label(maskDialogCategory);
            drawReadableText(context,textRenderer,groupLabel,
                    x+Math.max(40,(w-textRenderer.getWidth(groupLabel))/2),y+107,WHITE);
            context.fill(x+12,y+128,x+12+groupW,y+150,PANEL_ALT);
            context.fill(x+16+groupW,y+128,x+16+groupW*2,y+150,PANEL_ALT);
            drawReadableText(context,textRenderer,"+ Вся категория",x+18,y+134,ACCENT);
            drawReadableText(context,textRenderer,"− Вся категория",x+22+groupW,y+134,WHITE);
        }
        int cols=maskColumns(),cellW=maskCellWidth();
        List<String> entries=maskBlockEntries();
        maskDialogScroll=Math.clamp(maskDialogScroll,0,maskMaxScroll());
        int first=maskDialogScroll*cols;
        for(int index=first;index<Math.min(entries.size(),first+maskRows()*cols);index++){
            int k=index-first,bx=x+12+(k%cols)*cellW,by=y+maskListTop()+(k/cols)*49;
            String id=entries.get(index);
            context.fill(bx,by,bx+cellW-4,by+46,("paint".equals(maskDialog)?paintBlock.equals(id):"gradient".equals(maskDialog)?gradientStops.contains(id):chosen.contains(id))?EditorPalette.ACTIVE:PANEL_ALT);
            Identifier parsed=Identifier.tryParse(id);
            if(parsed!=null&&Registries.BLOCK.containsId(parsed))context.drawItem(itemIcon(parsed.toString()),bx+5,by+5);
            if("paint".equals(maskDialog)?paintBlock.equals(id):"gradient".equals(maskDialog)?gradientStops.contains(id):chosen.contains(id))drawReadableText(context,textRenderer,"✓",bx+cellW-17,by+5,ACCENT);
            String label=blockLabel(id);
            int maxText=cellW-10;
            if(textRenderer.getWidth(label)>maxText)label=textRenderer.trimToWidth(label,Math.max(2,maxText-textRenderer.getWidth("…")))+"…";
            drawReadableText(context,textRenderer,label,bx+5,by+29,WHITE);
        }
        var bar=maskScrollMetrics();
        int tx=maskTrackX(),ty=maskTrackY();
        context.fill(tx,ty,tx+8,ty+bar.trackHeight(),EditorPalette.RAISED);
        int thumbY=ty+bar.thumbTop();
        context.fill(tx,thumbY,tx+8,thumbY+bar.thumbHeight(),bar.maxScroll()>0?ACCENT:MUTED);
        String range=entries.isEmpty()?"0 / 0":
                (first+1)+"–"+Math.min(entries.size(),first+maskRows()*cols)+" / "+entries.size();
        if("paint".equals(maskDialog)) {
            drawScaledReadableText(context,range,x+12,y+h-23,MUTED,0.88f);
            context.fill(x+w-161,y+h-32,x+w-12,y+h-9,PANEL_ALT);
            context.fill(x+w-161,y+h-32,x+w-12,y+h-31,BOOK_GOLD);
            drawScaledReadableText(context,"Очистить недавние",x+w-153,y+h-25,WHITE,0.88f);
        }
        if(!"paint".equals(maskDialog)) {
            String footer="gradient".equals(maskDialog)?"В градиенте: "+gradientStops.size()+" блока(ов)":
                    "Выбрано: "+chosen.size()+"/128 · "+(maskDialogScroll+1)+"/"+(maskMaxScroll()+1);
            if(maskGroupMode() && !maskBatchNotice.isBlank())footer=maskBatchNotice+" · "+chosen.size()+"/128";
            drawReadableText(context,textRenderer,footer,x+12,y+h-20,MUTED);
            int rangeW=textRenderer.getWidth(range);
            if(rangeW+textRenderer.getWidth(footer)+34<w)
                drawReadableText(context,textRenderer,range,x+w-12-rangeW,y+h-20,MUTED);
        }
    }

    private String harmonyName() { return switch (harmony) {
        case "complement" -> "контрастная"; case "triad" -> "триадная";
        case "split_complement" -> "разделённая"; case "tetrad" -> "тетра́да";
        case "monochrome" -> "монохромная"; default -> "аналоговая";
    }; }
    private void biomeWidgets() {
        int x=toolX()+4;
        int y=brushShapeButtonY()+27;
        int w=toolW()-10;
        ButtonWidget biomeButton=addDrawableChild(ButtonWidget.builder(Text.empty(),b->
                openOptionMenu("biome_select",x,y,w)).dimensions(x,y,w,24).build());
        compactLabels.add(new CompactLabel(biomeButton,"Биом: "+biomeLabel(biome)+" ▾",false));
        helpTips.add(new HelpTip(x,y,w,24,
                "Выбор биома для кисти. Список открывается в одной табличке и включает больше биомов, чем быстрые кнопки прежней версии."));
    }
    private static String shortId(String id) {
        String text = id.replace("minecraft:", "");
        return text.length() > 19 ? text.substring(0, 18) + "…" : text;
    }
    private static String biomeLabel(String id) {
        for (int i = 0; i < BIOME_IDS.length; i++) {
            if (BIOME_IDS[i].equals(id)) {
                String[] labels = OptionMenuChoices.optionMenuLabels("biome_select");
                if (i < labels.length) return labels[i];
            }
        }
        return shortId(id);
    }
    private static final int SLIDER_ROW = EditorSliderLayout.ROW_HEIGHT;

    private boolean isNeighborTool() { return ToolSliderCatalog.isNeighborTool(tool); }
    private boolean isDiscreteTool() { return ToolSliderCatalog.isDiscreteTool(tool); }
    
    private int[] activeSliders() { return ToolSliderCatalog.activeSliders(tool,category,brushShape); }
    private boolean natureHeaderRow() {
        return category.equals("Природа") && !biomeMode();
    }
    private int brushShapeButtonY() {
        return EditorToolLayout.shapeY(tool, biomeMode(), natureHeaderRow());
    }
    private int parameterTop() {
        return EditorToolLayout.parametersY(tool, biomeMode(), natureHeaderRow());
    }
    private int actionsY() {return sliderY(activeSliders().length)+4;}
    private int sliderLeft() { return toolX() + 4; }
    private int sliderWidth() { return toolW() - 16; }
    
    private String detailedSliderHelp(int index) { return ToolSliderCatalog.detailedSliderHelp(index,tool,brushShape,toolName()); }
    private String sliderHint(int index) { return ToolSliderCatalog.sliderHint(index,tool); }
    private String sliderName(int type) { return ToolSliderCatalog.sliderName(type,brushShape); }
    private String sliderValue(int type) { return switch(type) {
        case 0 -> reach + " б."; case 1 -> radius + " б.";
        case 2 -> strength + "%";case 3 -> (2 * kernel + 1) + "×" + (2 * kernel + 1);
        case 5 -> slope+" б.";
        case 7 -> natureAngle+"°";case 8 -> natureMoisture+"%";
        case 9 -> naturePatch+" б.";case 10 -> natureDetail+"%";
        case 11 -> natureMinY+"";case 12 -> natureMaxY+"";case 13 -> natureSeed+"";
        case 14 -> natureFeather+"°";case 15 -> natureStrataThickness+" б.";
        case 16 -> natureStrataTilt+"";case 17 -> brushHeight+" б.";
        default -> saturationSteps+" шт.";
    }; }
    private double sliderProgress(int type) { return switch (type) {
        case 0 -> (reach - 8) / 248.0; case 1 -> (radius - 1) / 15.0;
        case 2 -> strength / 100.0;case 3 -> (kernel - 1) / 2.0;
        case 5 -> slope/8.0;
        case 7 -> natureAngle/90.0;case 8 -> natureMoisture/100.0;
        case 9 -> (naturePatch-3)/29.0;case 10 -> natureDetail/100.0;
        case 11 -> (natureMinY+64)/384.0;case 12 -> (natureMaxY+64)/384.0;
        case 13 -> natureSeed/9999.0;case 14 -> natureFeather/30.0;
        case 15 -> (natureStrataThickness-2)/22.0;case 16 -> (natureStrataTilt+8)/16.0;
        case 17 -> (brushHeight-1)/15.0;
        default -> (saturationSteps-1)/3.0;
    }; }
    private void updateSlider(int type, double x) {
        double progress = Math.clamp((x - sliderLeft()) / sliderWidth(), 0.0, 1.0);
        int old = switch(type) {
            case 0 -> reach;case 1 -> radius;case 2 -> strength;case 3 -> kernel;
            case 5 -> slope;case 7 -> natureAngle;case 8 -> natureMoisture;
            case 9 -> naturePatch;case 10 -> natureDetail;case 11 -> natureMinY;
            case 12 -> natureMaxY;case 13 -> natureSeed;case 14 -> natureFeather;
            case 15 -> natureStrataThickness;case 16 -> natureStrataTilt;
            case 17 -> brushHeight;default -> saturationSteps;
        };
        int newer = switch(type) {
            case 0 -> 8 + (int)Math.round(progress * 248.0);
            case 1 -> 1 + (int)Math.round(progress * 15.0);
            case 2 -> (int)Math.round(progress * 100.0);
            case 3 -> 1 + (int)Math.round(progress * 2.0);
            case 4 -> 1 + (int)Math.round(progress * 15.0);
            case 5 -> (int)Math.round(progress * 8.0);
            case 7 -> (int)Math.round(progress * 90.0);
            case 8,10 -> (int)Math.round(progress * 100.0);
            case 9 -> 3 + (int)Math.round(progress * 29.0);
            case 11,12 -> -64 + (int)Math.round(progress * 384.0);
            case 13 -> (int)Math.round(progress * 9999.0);
            case 14 -> (int)Math.round(progress * 30.0);
            case 15 -> 2 + (int)Math.round(progress * 22.0);
            case 16 -> -8 + (int)Math.round(progress * 16.0);
            case 17 -> 1 + (int)Math.round(progress * 15.0);
            default -> 1 + (int)Math.round(progress * 3.0);
        };
        if (newer == old) return;
        switch(type) {
            case 0 -> reach=newer;case 1 -> radius=newer;case 2 -> strength=newer;
            case 3 -> kernel=newer;case 5 -> slope=newer;
            case 6 -> saturationSteps=newer;case 7 -> natureAngle=newer;
            case 8 -> natureMoisture=newer;case 9 -> naturePatch=newer;case 10 -> natureDetail=newer;
            case 11 -> natureMinY=Math.min(newer,natureMaxY);
            case 12 -> natureMaxY=Math.max(newer,natureMinY);
            case 13 -> natureSeed=newer;case 14 -> natureFeather=newer;
            case 15 -> natureStrataThickness=newer;case 16 -> natureStrataTilt=newer;
            case 17 -> brushHeight=newer;
        }
        long now = System.nanoTime();
        if (now - lastReachSync > 120_000_000L) {sendSlider(type);lastReachSync=now;}
    }
    private void sendSlider(int type) {
        switch(type) {
            case 0 -> send("terrainfx reach " + reach);
            case 1 -> send("terrainfx radius " + radius);
            case 2 -> send("terrainfx strength " + strength);
            case 3 -> send("terrainfx kernel " + kernel);
            case 5 -> send("terrainfx slope " + slope);
            case 6 -> send("terrainfx saturation-steps " + saturationSteps);
            case 7 -> send("terrainfx nature cliff-angle " + natureAngle);
            case 8 -> send("terrainfx nature moisture " + natureMoisture);
            case 9 -> send("terrainfx nature patch-size " + naturePatch);
            case 10 -> send("terrainfx nature detail " + natureDetail);
            case 11 -> send("terrainfx nature min-y " + natureMinY);
            case 12 -> send("terrainfx nature max-y " + natureMaxY);
            case 13 -> send("terrainfx nature seed " + natureSeed);
            case 14 -> send("terrainfx nature feather " + natureFeather);
            case 15 -> send("terrainfx nature strata-thickness " + natureStrataThickness);
            case 16 -> send("terrainfx nature strata-tilt " + natureStrataTilt);
            case 17 -> send("terrainfx brush-height " + brushHeight);
        }
    }
    private int sliderAt(double x, double y) {
        if (x < sliderLeft() - 3 || x > sliderLeft() + sliderWidth() + 3) return -1;
        int[] sliders = activeSliders();
        for(int row = 0;row < sliders.length;row++) {
            int by = sliderY(row) + EditorSliderLayout.BAR_OFFSET;
            if(row>=commonSliderCount() && (sliderY(row)<toolSectionTop() || by+5>toolSectionBottom()))continue;
            if(by+5>historyTop()-5)continue;
            if(EditorSliderLayout.hits(sliderY(row),y)) return sliders[row];
        }
        return -1;
    }

    private boolean isWorld(double x,double y) {
        return !gradientEditorOpen && optionMenuKind==null && EditorLayout.overWorld(x,y,width,height);
    }
    public static double mouseGuiX() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.mouse.getX() / client.getWindow().getScaleFactor();
    }
    public static double mouseGuiY() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.mouse.getY() / client.getWindow().getScaleFactor();
    }

    private void captureCameraCursor(Click click) {
        if (client == null) return;
        long handle = client.getWindow().getHandle();
        double scale = client.getWindow().getScaleFactor();
        originalCursorX = click.x() * scale;
        originalCursorY = click.y() * scale;
        cameraDrag = true;
        cursorCaptured = true;
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        double[] mousePosX = new double[1];
        double[] mousePosY = new double[1];
        GLFW.glfwGetCursorPos(handle, mousePosX, mousePosY);
        lastCameraMouseX = mousePosX[0];
        lastCameraMouseY = mousePosY[0];
        if (GLFW.glfwRawMouseMotionSupported()) {
            boolean raw = client.options.getRawMouseInput().getValue();
            GLFW.glfwSetInputMode(handle, GLFW.GLFW_RAW_MOUSE_MOTION, raw ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
        }
    }
    private void updateCameraLook() {
        if (!cursorCaptured || !cameraDrag || client == null) return;
        long handle = client.getWindow().getHandle();
        if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE
                || GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            releaseCameraCursor();
            return;
        }
        double[] mouseX = new double[1];
        double[] mouseY = new double[1];
        GLFW.glfwGetCursorPos(handle, mouseX, mouseY);
        double dx = Math.clamp(mouseX[0] - lastCameraMouseX, -100.0, 100.0);
        double dy = Math.clamp(mouseY[0] - lastCameraMouseY, -100.0, 100.0);
        lastCameraMouseX = mouseX[0];
        lastCameraMouseY = mouseY[0];
        if (dx == 0.0 && dy == 0.0) return;
        double scale = client.getWindow().getScaleFactor();
        double sensitivity = client.options.getMouseSensitivity().getValue();
        double horizontal = EditorLookMath.cursorDelta(dx / scale, scale, sensitivity);
        double vertical = EditorLookMath.cursorDelta(dy / scale, scale, sensitivity);
        if (invertCamera) { horizontal = -horizontal; vertical = -vertical; }
        if (client.options.getInvertMouseY().getValue()) vertical = -vertical;
        EditorFreeCamera.look(horizontal, vertical);
    }

    private void releaseCameraCursor() {
        cameraDrag = false;
        if (!cursorCaptured || client == null) return;
        cursorCaptured = false;
        long handle = client.getWindow().getHandle();
        if (GLFW.glfwRawMouseMotionSupported())
            GLFW.glfwSetInputMode(handle, GLFW.GLFW_RAW_MOUSE_MOTION, GLFW.GLFW_FALSE);
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        GLFW.glfwSetCursorPos(handle, originalCursorX, originalCursorY);
    }

    private int hsvX() {return rx()+10;}
    private int hsvY() {return HsvPanelLayout.PICKER_Y;}
    private int hsvSize() {return HsvPanelLayout.pickerSize(pw(),height);}
    private int hueY() {return hsvY()+hsvSize()+8;}
    private int rgbY() {return hueY()+19;}
    private void setPickedRgb(int rgb) {
        int exactRgb=rgb&0xFFFFFF;
        int[] hsv=HsvColor.hsv(exactRgb);
        if(wheelStage==0){helpRgb=exactRgb;helpHue=hsv[0];helpSat=hsv[1];helpLight=hsv[2];}
        else {endRgb=exactRgb;endHue=hsv[0];endSat=hsv[1];endLight=hsv[2];}
    }
    private void syncPickedRgbFromHsv() {
        if(wheelStage==0)helpRgb=HsvColor.rgb(helpHue,helpSat,helpLight);
        else endRgb=HsvColor.rgb(endHue,endSat,endLight);
    }
    private void setRgbChannel(int channel,double cursorX) {
        int value=Math.clamp((int)Math.round(255*(cursorX-hsvX())/Math.max(1,pw()-22)),0,255);
        // Other RGB channels must remain byte-for-byte unchanged.
        setPickedRgb(HsvColor.channel(chosenHelpRgb(),channel,value));
    }
    private void updateHsvControl(int control,double mx,double my) {
        if(control>=0 && control<3){setRgbChannel(control,mx);return;}
        if(control==3){
            int h=Math.clamp((int)Math.round(359*(mx-hsvX())/Math.max(1,hsvSize()-1)),0,359);
            if(wheelStage==0)helpHue=h;else endHue=h;
        } else if(control==4){
            int s=Math.clamp((int)Math.round(100*(mx-hsvX())/Math.max(1,hsvSize()-1)),0,100);
            int v=Math.clamp((int)Math.round(100*(1-(my-hsvY())/(double)Math.max(1,hsvSize()-1))),0,100);
            if(wheelStage==0){helpSat=s;helpLight=v;}
            else {endSat=s;endLight=v;}
        } else if(control==5 || control==6){
            int value=Math.clamp((int)Math.round(100*(mx-hsvX())/Math.max(1,pw()-22)),0,100);
            if(control==5)helpColorWeight=value;else helpVariation=value;
        }
        // HSV is an intentional multi-channel edit; only RGB sliders preserve the other channels.
        if(control==3 || control==4)syncPickedRgbFromHsv();
    }
    
    private void drawHelpWheel(DrawContext context) {
        int x=hsvX(),y=hsvY(),size=hsvSize();
        int hue=wheelStage==0?helpHue:endHue;
        int sat=wheelStage==0?helpSat:endSat;
        int val=wheelStage==0?helpLight:endLight;
        // HSV value is linear in RGB at a fixed hue/saturation. A vertical
        // gradient is visually continuous and avoids ~1,000 GUI rectangles
        // per frame (reduced to roughly size/5 vertical strips).
        if (hsvCachedHue != hue || hsvCachedSize != size) {
            hsvColumnColors = new int[(size + 4) / 5];
            for(int col=0; col<size; col+=5) {
                int saturation = Math.clamp((int)Math.round(100d*col/Math.max(1,size-1)),0,100);
                hsvColumnColors[col/5] = 0xFF000000 | HsvColor.rgb(hue,saturation,100);
            }
            hueBarColors = new int[(size+1)/2];
            for(int col=0;col<size;col+=2) {
                hueBarColors[col/2] = 0xFF000000 | HsvColor.rgb((int)(360d*col/size),100,100);
            }
            hsvCachedHue = hue;
            hsvCachedSize = size;
        }
        for (int col=0;col<size;col+=5)
            context.fillGradient(x+col,y,x+Math.min(size,col+5),y+size,
                    hsvColumnColors[col/5],0xFF000000);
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
            context.fill(x+col,hueY(),x+Math.min(size,col+2),hueY()+9,hueBarColors[col/2]);
        int selection=x+(int)Math.round(size*hue/360d);
        context.fill(selection-1,hueY()-2,selection+2,hueY()+11,WHITE);
        // Compact RGB and texture sliders; the palette preview now sits next to HSV.
        int[] parts={(chosenHelpRgb()>>16)&255,(chosenHelpRgb()>>8)&255,chosenHelpRgb()&255};
        String[] labels={"R", "G", "B"};
        for(int i=0;i<3;i++){
            int yy=HsvPanelLayout.rgbY(rgbY(),i);
            drawReadableText(context,textRenderer,labels[i]+": "+parts[i],x,yy,WHITE);
            int track=yy+13,w=pw()-22;
            context.fill(x,track,x+w,track+4,BORDER);
            context.fill(x,track,x+(int)Math.round(w*parts[i]/255d),track+4,ACCENT);
        }
        int[] values={helpColorWeight,helpVariation};
        String[] controls={"Приоритет цвета", "Пестрота текстуры"};
        for(int i=0;i<2;i++){
            int yy=HsvPanelLayout.textureY(rgbY(),i);
            drawFittedReadableText(context,controls[i]+" · "+values[i]+"%",
                    x,yy,Math.max(28,pw()-22),WHITE,1.0f);
            context.fill(x,yy+13,x+pw()-22,yy+17,BORDER);
            context.fill(x,yy+13,x+(int)Math.round((pw()-22)*values[i]/100d),yy+17,ACCENT);
        }
        drawHsvPalettePreview(context);
        drawFittedReadableText(context,"БЛОКИ · "+helpMatches.size(),
                x,HsvPanelLayout.matchesHeaderY(rgbY())+3,Math.max(20,pw()-106),MUTED,0.87f);
        if(helpMatches.isEmpty())
            drawFittedReadableText(context,"Блоки не найдены",x,helpListTop()+7,pw()-22,MUTED,0.89f);
        else if(helpVisibleRows()==0)
            drawFittedReadableText(context,"Увеличь высоту окна",x,helpListTop()+3,pw()-22,MUTED,0.85f);
        if(maxHelpScroll()>0)
            drawFittedReadableText(context,"Колёсико: "+(helpScroll+1)+"–"
                    +Math.min(helpMatches.size(),helpScroll+helpVisibleRows())+" / "+helpMatches.size(),
                    x,Math.min(height-13,helpListTop()
                            +((helpVisibleRows()+helpColumns()-1)/helpColumns())*HELP_ROW+2),pw()-22,MUTED,0.82f);
    }

    private int[] recommendedPreviewColors(int columns, int rows) {
        if (columns <= 0 || rows <= 0 || helpMatches.isEmpty()) return new int[0];
        long revision = TexturePaletteAnalyzer.revision();
        if (cachedRecommendedMatches != helpMatches
                || cachedRecommendedColumns != columns || cachedRecommendedRows != rows
                || cachedRecommendedPatchSize != previewPatchSize || cachedRecommendedSeed != natureSeed
                || cachedRecommendedRevision != revision || !cachedRecommendedTerrain.equals(previewTerrain)) {
            int count = helpMatches.size();
            List<Integer> shares = new ArrayList<>(count);
            int[] palette = new int[count];
            for (int i = 0; i < count; i++) {
                shares.add(Math.max(1, count - i));
                palette[i] = 0xFF000000 | actualColor(helpMatches.get(i).id());
            }
            ru.gravityforest.terrainmorph.core.PalettePatchPreview.Prepared distribution =
                    ru.gravityforest.terrainmorph.core.PalettePatchPreview.prepare(
                            shares, Math.max(4, previewPatchSize), natureSeed + 31, previewTerrain);
            int[] colors = new int[columns * rows];
            for (int row = 0; row < rows; row++) for (int col = 0; col < columns; col++) {
                int index = distribution.pick(col, row);
                colors[row * columns + col] = index >= 0 && index < count
                        ? palette[index] : EditorPalette.PANEL;
            }
            cachedRecommendedColors = colors;
            cachedRecommendedMatches = helpMatches;
            cachedRecommendedColumns = columns;
            cachedRecommendedRows = rows;
            cachedRecommendedPatchSize = previewPatchSize;
            cachedRecommendedSeed = natureSeed;
            cachedRecommendedRevision = revision;
            cachedRecommendedTerrain = previewTerrain;
        }
        return cachedRecommendedColors;
    }

    private void drawHsvPalettePreview(DrawContext context) {
        int size=hsvSize();
        int x=HsvPanelLayout.paletteX(hsvX(),size);
        int w=HsvPanelLayout.paletteWidth(pw(),size);
        int y=hsvY();
        if(w<20)return;
        drawFittedReadableText(context,"ПРЕДПРОСМОТР",x,
                HsvPanelLayout.paletteTitleY(y),w,MUTED,0.80f);
        int previewY=HsvPanelLayout.palettePatchY(y);
        int previewHeight=HsvPanelLayout.palettePatchHeight(size);
        context.fill(x,previewY,x+w,previewY+previewHeight,EditorPalette.RAISED);
        if(helpMatches.isEmpty()) {
            drawFittedReadableText(context,"НЕТ РЕКОМЕНДАЦИЙ",x,previewY+previewHeight/2-4,w,MUTED,0.72f);
            return;
        }
        // Right-side preview is a pixel graph built from HSV recommendations,
        // not from the current gradient selection.
        int pixel = 3;
        int columns = Math.max(6, w / pixel);
        int rows = Math.max(6, previewHeight / pixel);
        int[] colors = recommendedPreviewColors(columns, rows);
        for(int row=0; row<rows; row++) for(int col=0; col<columns; col++) {
            int left = x + col * w / columns;
            int right = x + (col + 1) * w / columns;
            int top = previewY + row * previewHeight / rows;
            int bottom = previewY + (row + 1) * previewHeight / rows;
            context.fill(left, top, right, bottom, colors[row * columns + col]);
        }
        drawRecommendedMaterialRibbon(context,x,HsvPanelLayout.paletteRibbonY(y,size),w,7);
        drawFittedReadableText(context,"РЕКОМЕНДОВАНО · "+helpMatches.size(),
                x,HsvPanelLayout.paletteRibbonY(y,size)+10,w,MUTED,0.74f);
    }

    /** Left-side full gradient: order, weight and transition softness of every active stop. */
    private void drawGradientTransitionPreview(DrawContext context,int x,int y,int width,int barHeight) {
        if(width<=0 || barHeight<=0)return;
        context.fill(x,y,x+width,y+barHeight,EditorPalette.RAISED);
        if(gradientStops.isEmpty() || gradientWeights.size()!=gradientStops.size())return;
        java.util.List<Integer> weights=GradientWeights.normalize(gradientStops,gradientWeights);
        int columns=Math.max(gradientStops.size(),(width+1)/2);
        int rows=Math.max(1,(barHeight+1)/2);
        int[] bands=ru.gravityforest.terrainmorph.core.GradientPreviewBands.indices(weights,columns);
        ru.gravityforest.terrainmorph.core.GradientDither.Prepared preparedDither =
                ru.gravityforest.terrainmorph.core.GradientDither.prepare(weights,gradientSoftness);
        int[] colors=new int[gradientStops.size()];
        for(int i=0;i<colors.length;i++)colors[i]=0xFF000000|actualColor(gradientStops.get(i));
        for(int row=0;row<rows;row++)for(int column=0;column<columns;column++) {
            int base=bands[column];
            int mixed=preparedDither.index(
                    (column+0.5)/(double)columns,column*2,row*2,0);
            int index=Math.abs(mixed-base)<=1?mixed:base;
            int left=x+column*width/columns,right=x+(column+1)*width/columns;
            int top=y+row*barHeight/rows,bottom=y+(row+1)*barHeight/rows;
            if(right>left && bottom>top)context.fill(left,top,right,bottom,colors[index]);
        }
    }

    private void renderEditorTip(DrawContext context,int mx,int my) {
        if(client==null)return;
        HelpTip hovered=null;
        for(HelpTip tip:helpTips) {
            if(mx>=tip.x()&&mx<tip.x()+tip.w()&&my>=tip.y()&&my<tip.y()+tip.h()) {
                hovered=tip;break;
            }
        }
        if(hovered==null || anyModalOpen())return;
        long handle=client.getWindow().getHandle();
        boolean expanded=GLFW.glfwGetKey(handle,GLFW.GLFW_KEY_LEFT_SHIFT)==GLFW.GLFW_PRESS ||
                GLFW.glfwGetKey(handle,GLFW.GLFW_KEY_RIGHT_SHIFT)==GLFW.GLFW_PRESS;
        String detail=hovered.description();
        String brief=detail;
        int titleSeparator=brief.indexOf(" — ");
        if(titleSeparator>=0) brief=brief.substring(0,titleSeparator);
        else {int separator=brief.indexOf(". ");if(separator>=0)brief=brief.substring(0,separator+1);}
        if(brief.length()>105)brief=brief.substring(0,102)+"…";
        String content=expanded ? detail : brief+"  §7[Shift: подробнее]";
        
        int widthLimit=Math.min(expanded?340:228,Math.max(110,width-22));
        java.util.List<String> lines=new java.util.ArrayList<>();
        for(String segment:content.split("\\n")) {
            StringBuilder line=new StringBuilder();
            for(String word:segment.split(" ")) {
                String candidate=line.isEmpty()?word:line+" "+word;
                if(!line.isEmpty()&&textRenderer.getWidth(EditorFont.body(candidate))>widthLimit-18) {
                    lines.add(line.toString());line.setLength(0);
                }
                if(!line.isEmpty())line.append(' ');
                line.append(word);
            }
            if(!line.isEmpty())lines.add(line.toString());
        }
        if(lines.isEmpty())return;
        int visible=Math.min(lines.size(),Math.max(1,(height-22)/12));
        int boxH=visible*12+14;
        int x=Math.clamp(mx+13,5,Math.max(5,width-widthLimit-5));
        int y=Math.clamp(my+15,5,Math.max(5,height-boxH-5));
        context.fill(x,y,x+widthLimit,y+boxH,PANEL);
        context.fill(x,y,x+widthLimit,y+1,ACCENT);
        context.fill(x,y,x+1,y+boxH,BORDER);
        context.fill(x+widthLimit-1,y,x+widthLimit,y+boxH,BORDER);
        for(int i=0;i<visible;i++) {
            String line=lines.get(i).replace("§7", "");
            if(textRenderer.getWidth(EditorFont.body(line))>widthLimit-16)
                line=textRenderer.trimToWidth(line,widthLimit-23)+"…";
            drawReadableText(context, textRenderer,Text.literal(line),x+8,y+7+i*12,WHITE);
        }
    }

    private void drawEnvironmentDialog(DrawContext context) {
        NatureEnvironmentDialog.draw(context, textRenderer, width, height,
                natureEnvironment, natureGeology, WHITE, ACCENT, MUTED);
    }
    private boolean clickEnvironmentDialog(Click click) {
        NatureEnvironmentDialog.Selection selection = NatureEnvironmentDialog.select(
                width, height, click.x(), click.y());
        switch (selection.action()) {
            case CLOSE -> {natureEnvironmentOpen=false;refreshLayout();}
            case GEOLOGY -> {
                int index=0;
                for(int j=0;j<GeologyProfile.MODES.length;j++)
                    if(GeologyProfile.MODES[j].equals(natureGeology)){index=j;break;}
                natureGeology=GeologyProfile.MODES[(index+1)%GeologyProfile.MODES.length];
                send("terrainfx nature geology " + natureGeology);
                send("terrainfx nature grass-mode " + natureGrassMode);
            }
            case ENVIRONMENT -> {
                natureEnvironment=selection.environment();
                send("terrainfx nature environment " + natureEnvironment);
                send("terrainfx nature geology " + natureGeology);
                send("terrainfx nature grass-mode " + natureGrassMode);
                natureEnvironmentOpen=false;
                refresh();
            }
            case NONE -> { }
        }
        return true;
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        if(natureEnvironmentOpen)return clickEnvironmentDialog(click);
        if (manualOpen) {
            int mw=Math.min(540,width-32),mx=(width-mw)/2,my=(height-Math.min(360,height-28))/2;
            if(click.y()>=my+37 && click.y()<my+61 && click.x()>=mx+10 && click.x()<mx+mw-10) {
                manualPage=Math.clamp((int)((click.x()-mx-10)/(double)(mw-20)*7),0,6);
                manualToolIndex=-1;
                rebindAction=null;
            } else if(manualPage==6 && click.y()>=my+73 && click.y()<my+73+8*29
                    && click.x()>=mx+13 && click.x()<mx+mw-13) {
                int column=click.x()<mx+mw/2?0:1;
                int row=(int)((click.y()-my-73)/29);
                applyCorrectionSetting(column*8+row);
            } else if(manualPage==2 && click.y()>=my+88 && click.y()<my+124
                    && click.x()>=mx+17 && click.x()<mx+mw-17) {
                gradientLimit = ru.gravityforest.terrainmorph.core.GradientLimit.next(gradientLimit);
                send("terrainfx gradient limit " + gradientLimit);
                savePreferences();
                refreshLayout();
            } else if(manualPage==4 && click.y()>=my+82 && click.y()<my+112
                    && click.x()>=mx+17 && click.x()<mx+mw-17) {
                affectOtherBlocks=!affectOtherBlocks;
                send("terrainfx affect-other-blocks " + (affectOtherBlocks ? 1 : 0));
                savePreferences();
                refreshLayout();
            } else if(manualPage==4 && click.y()>=my+194 && click.y()<my+225
                    && click.x()>=mx+17 && click.x()<mx+mw-17) {
                fastChunkWrites=!fastChunkWrites;
                send("terrainfx fast-chunk-writes " + (fastChunkWrites ? 1 : 0));
                savePreferences();
                refreshLayout();
            } else if(manualPage==0 && click.y()>=my+72 && click.y()<my+72+6*27
                    && click.x()>=mx+12 && click.x()<mx+mw-12) {
                int column=click.x()<mx+mw/2?0:1;
                int row=Math.clamp((int)((click.y()-my-72)/27),0,5);
                int index=column*6+row;
                if(index<SHORTCUT_ACTIONS.length) {
                    rebindAction=SHORTCUT_ACTIONS[index];
                    rebindMessage="Нажми свободную букву для: "+SHORTCUT_LABELS[index];
                }
            } else if(manualPage==5 && click.y()>=my+68 && click.y()<my+92) {
                manualCategoryIndex=Math.floorMod(manualCategoryIndex+(click.x()<mx+mw/2?-1:1),5);
                manualToolIndex=-1;
            } else if(manualPage==5 && manualToolIndex>=0 && click.y()>my+Math.min(360,height-28)-39) {
                manualToolIndex=-1;
            } else if(manualPage==5 && click.y()>=my+102 && click.y()<my+102+9*29) {
                Tool[][] catalog={TONAL,COLOUR,MORPHOLOGY,SMOOTHING,NATURE};
                int row=(int)((click.y()-my-102)/29);
                if(row<catalog[manualCategoryIndex].length) manualToolIndex=row;
            } else if(click.y()<my || click.y()>my+Math.min(360,height-28) || click.x()<mx || click.x()>mx+mw
                    || click.y()<my+34 && click.x()>mx+mw-38) {
                manualOpen=false;
                refreshLayout();
            }
            return true;
        }
        if(maskDialog!=null)return clickMaskDialog(click);
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && "masks".equals(rightPanel)
                && heightMaskEnabled && !manualOpen && optionMenuKind==null) {
            if(click.x()>=rx()+7 && click.x()<=rx()+pw()-7) {
                if(click.y()>=MaskPageLayout.LOWER_SLIDER_HIT_TOP
                        && click.y()<=MaskPageLayout.LOWER_SLIDER_HIT_BOTTOM)heightMaskDrag=0;
                else if(click.y()>=MaskPageLayout.UPPER_SLIDER_HIT_TOP
                        && click.y()<=MaskPageLayout.UPPER_SLIDER_HIT_BOTTOM)heightMaskDrag=1;
                if(heightMaskDrag>=0) {
                    updateHeightMaskSlider(heightMaskDrag,click.x());return true;
                }
            }
        }
        if(hsvEyedropperActive && !anyModalOpen() && isWorld(click.x(),click.y())) {
            if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT || click.button()==GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                sampleHsvAt(click.x(),click.y());refresh();return true;
            }
        }
        
        if(optionMenuKind!=null){
            String[] choices=OptionMenuChoices.optionMenuLabels(optionMenuKind);
            int rowH=18,top=optionMenuY+17;
            if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && click.x()>=optionMenuX && click.x()<optionMenuX+optionMenuW
                    && click.y()>=top && click.y()<top+choices.length*rowH){
                selectOptionMenu((int)((click.y()-top)/rowH));return true;
            }
            optionMenuKind=null;refreshLayout();return true;
        }
        if(gradientEditorOpen && !insideGradientPopup(click.x(),click.y())){
            gradientEditorOpen=false;refreshLayout();return true;
        }
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && !anyModalOpen()
                && gradientInlineBarHit(click.x(),click.y()))return true;
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if(ToolMaterialPolicy.hasExplicitBlockPicker(tool)
                    && click.x()>=recentTrackX() && click.x()<=recentTrackX()+recentTrackW()
                    && click.y()>=recentTrackY()-1 && click.y()<=recentTrackY()+6
                    && maxRecentOffset()>0) {
                recentScrollbarDrag=true;updateRecentScroll(click.x());return true;
            }
            if(click.x()>=listX()+listW()-7 && click.x()<=listX()+listW()+1
                    && click.y()>=listScrollbarTop() && click.y()<=listScrollbarTop()+listScrollbarHeight()
                    && maxToolScroll()>0) {
                toolScrollbarDrag=true;updateToolListScroll(click.y());return true;
            }
            if(click.x()>=toolX()+toolW()-10 && click.x()<=toolX()+toolW()+1
                    && click.y()>=settingsScrollbarTop() && click.y()<=toolSectionBottom()
                    && maxSettingsScroll()>0) {
                settingsScrollbarDrag=true;updateSettingsScroll(click.y());return true;
            }
        }
        int logTop=historyTop();
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && click.x()>=toolX() &&
                click.x()<toolX()+toolW() && click.y()>=logTop+29 && click.y()<height-6) {
            if(click.x()>=toolX()+toolW()-12) {
                int usable=historyRows()*14-12;
                int y=(int)(click.y()-(logTop+26));
                operationScroll=Math.clamp((int)Math.round(Math.max(0,y)/Math.max(1.0,usable)
                        *Math.max(0,OPERATIONS.size()-historyRows())),0,Math.max(0,OPERATIONS.size()-historyRows()));
            }
            return true;
        }
        if(rightPanel.equals("help") && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            int control=-1;
            double xx=click.x(),yy=click.y();
            if(xx>=hsvX()&&xx<=hsvX()+hsvSize()&&yy>=hsvY()&&yy<=hsvY()+hsvSize())control=4;
            else if(xx>=hsvX()&&xx<=hsvX()+hsvSize()&&yy>=hueY()-2&&yy<=hueY()+12)control=3;
            else if(xx>=hsvX()&&xx<=hsvX()+pw()-22){
                for(int i=0;i<3;i++)if(yy>=HsvPanelLayout.rgbY(rgbY(),i)+10
                        &&yy<=HsvPanelLayout.rgbY(rgbY(),i)+21)control=i;
                for(int i=0;i<2;i++)if(yy>=HsvPanelLayout.textureY(rgbY(),i)+11
                        &&yy<=HsvPanelLayout.textureY(rgbY(),i)+22)control=i+5;
            }
            if(control>=0){helpDrag=control;updateHsvControl(control,xx,yy);return true;}
        }
        if(isWorld(click.x(),click.y())) {lastWorldX=click.x();lastWorldY=click.y();}
        if (click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (gradientEditorOpen && !paletteSettingsOpen) {
                List<Integer> visible=visibleStops();
                for(int row=0;row<visibleStopRows();row++) {
                    if(stopScroll+row>=visible.size())break;
                    int index=visible.get(stopScroll+row);
                    int sy=stopListY()+row*STOP_ROW;
                    if(click.x()>=gradientPopupX()+6 && click.x()<gradientPopupX()+25 && click.y()>=sy && click.y()<sy+19) {
                        stopReorderFrom=index;stopReorderTo=index;return true;
                    }
                    if(controlDown() && click.x()>=gradientPopupX()+26 && click.x()<gradientPopupX()+gradientPopupWidth()-32
                            && click.y()>=sy && click.y()<sy+23) {
                        String id=gradientStops.get(index);
                        if(!multiSelectedStops.add(id))multiSelectedStops.remove(id);
                        return true;
                    }
                }
            }
            if (gradientEditorOpen && click.x() >= gradientPopupX()+7 && click.x() <= gradientPopupX()+gradientPopupWidth()-7
                    && click.y() >= gradientSoftnessY() && click.y() <= gradientSoftnessY()+20) {
                softnessDrag=true;
                updateGradientSoftness(click.x());
                return true;
            }
            List<Integer> visible=visibleStops();
            for(int row=0;row<(paletteSettingsOpen?0:visibleStopRows());row++) {
                int at=stopScroll+row;
                if(at>=visible.size())break;
                int by=stopListY()+row*STOP_ROW+19;
                if(click.x()>=gradientPopupX()+25&&click.x()<=gradientPopupX()+gradientPopupWidth()-72 && click.y()>=by&&click.y()<=by+10) {
                    weightDrag=visible.get(at);rememberPalette();
                    changeWeight(weightDrag,click.x());return true;
                }
            }
            if (gradientEditorOpen && !paletteSettingsOpen && click.x() >= gradientPopupX()+gradientPopupWidth()-12 && click.x() <= gradientPopupX()+gradientPopupWidth()-2
                    && click.y() >= stopTrackY && click.y() <= stopTrackY+stopTrackH) {
                stopScrollbarDrag=true;
                updateStopScroll(click.y());
                return true;
            }
            if (gradientEditorOpen) {
                
                
                if (presetName != null && presetName.mouseClicked(click,doubled)) {
                    setFocused(presetName);
                    return true;
                }
                if (presetName != null) presetName.setFocused(false);
                for (ButtonWidget modalButton : gradientModalButtons)
                    if (modalButton.mouseClicked(click,doubled)) return true;
                return true;
            }
            int i=sliderAt(click.x(),click.y());
            if(i>=0) {sliderDrag=i;updateSlider(i,click.x());return true;}
            if(isWorld(click.x(),click.y())) {captureCameraCursor(click);return true;}
        }
        if (gradientEditorOpen) return true;
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_RIGHT && isWorld(click.x(),click.y())) {
            if(!TerrainMorphClient.paintBusy())TerrainMorphClient.startPaint(click.x(),click.y());
            return true;
        }
        return super.mouseClicked(click,doubled);
    }
    private net.minecraft.util.math.Vec3d cameraForward() {
        org.joml.Vector3f forward=new org.joml.Vector3f(0,0,-1)
                .rotate(client.gameRenderer.getCamera().getRotation());
        return new net.minecraft.util.math.Vec3d(forward.x(),forward.y(),forward.z());
    }

    @Override public boolean mouseScrolled(double mouseX,double mouseY,double horizontalAmount,double verticalAmount) {
        if(natureEnvironmentOpen || manualOpen || optionMenuKind!=null)return true;
        if(maskDialog!=null) {
            maskDialogScroll=Math.clamp(maskDialogScroll-(int)Math.signum(verticalAmount),0,maskMaxScroll());
            return true;
        }
        
        if(gradientEditorOpen){
            if(insideGradientPopup(mouseX,mouseY)){
                stopScroll=Math.clamp(stopScroll-(int)Math.signum(verticalAmount),0,maxStopScroll());
                refreshLayout();
            }
            return true;
        }
        if(!isWorld(mouseX,mouseY)) {
            int amount=(int)Math.signum(verticalAmount);
            if(mouseX>=listX() && mouseX<toolX()-4){
                toolListScroll=Math.clamp(toolListScroll-amount*52,0,maxToolScroll());refreshLayout();return true;
            }
            if(mouseX>=toolX()-4 && mouseX<toolX()+toolW()+2){
                if(overGradientList(mouseX,mouseY) && verticalAmount!=0){
                    gradientListScroll=Math.clamp(gradientListScroll-amount,0,maxGradientListScroll());
                    refreshLayout();return true;
                }
                if(mouseY>=historyTop()){
                    operationScroll=Math.clamp(operationScroll-amount,0,Math.max(0,OPERATIONS.size()-historyRows()));
                    return true;
                }
                if(mouseY>=toolSectionTop() && mouseY<toolSectionBottom()){
                    settingsScroll=Math.clamp(settingsScroll-amount*30,0,maxSettingsScroll());refreshLayout();
                }
                
                return true;
            }
            if(insideMaskSelectedList(mouseX,mouseY)) {
                maskSelectedScroll=Math.clamp(maskSelectedScroll-amount,0,maskSelectedMaxScroll());
                refresh();return true;
            }
            if(rightPanel.equals("help") && mouseX>=rx() && mouseX<rx()+pw()
                    && mouseY>=helpListTop()-20 && mouseY<=height-10) {
                helpScroll=Math.clamp(helpScroll-(int)Math.signum(verticalAmount),0,maxHelpScroll());
                refreshLayout();return true;
            }
            if(gradientEditorOpen && insideGradientPopup(mouseX,mouseY)){
                stopScroll=Math.clamp(stopScroll-(int)Math.signum(verticalAmount),0,maxStopScroll());
                refreshLayout();return true;
            }
            return super.mouseScrolled(mouseX,mouseY,horizontalAmount,verticalAmount);
        }
        if(client==null || client.player==null)return true;
        if(verticalAmount==0)return true;
        BlockHitResult hit=TerrainMorphClient.pickAtCursor(client,mouseX,mouseY,reach);
        net.minecraft.util.math.Vec3d direction;
        net.minecraft.util.math.Vec3d cameraEye=EditorFreeCamera.eyePosition();
        if(cameraEye==null)return true;
        if(hit!=null)direction=hit.getPos().subtract(cameraEye);
        else direction=cameraForward();
        if(direction.lengthSquared()<0.0001)return true;
        
        
        
        double worldDistance=hit==null?0.0:direction.length();
        double stepSpeed=cameraStep*0.45+Math.min(3.0,worldDistance*0.045);
        double speed=Math.min(6.0,Math.abs(verticalAmount)*stepSpeed);
        net.minecraft.util.math.Vec3d velocity=direction.normalize().multiply(Math.signum(verticalAmount)*speed);
        EditorFreeCamera.move(velocity);
        return true;
    }

    @Override public void mouseMoved(double x,double y) {
        if(anyModalOpen()) return;
        if(!cameraDrag && isWorld(x,y)) {lastWorldX=x;lastWorldY=y;}
        super.mouseMoved(x,y);
    }
    @Override public boolean mouseDragged(Click click,double dx,double dy) {
        if(maskDialog!=null) {
            if(maskScrollGrab>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT)dragMaskScroll(click.y());
            return true;
        }
        if(natureEnvironmentOpen || manualOpen || optionMenuKind!=null)return true;
        if(heightMaskDrag>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateHeightMaskSlider(heightMaskDrag,click.x());return true;
        }
        if(toolScrollbarDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT){updateToolListScroll(click.y());return true;}
        if(settingsScrollbarDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT){updateSettingsScroll(click.y());return true;}
        if(recentScrollbarDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT){updateRecentScroll(click.x());return true;}
        if(stopReorderFrom>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            int row=Math.clamp((int)((click.y()-stopListY())/STOP_ROW),0,visibleStopRows()-1);
            List<Integer> visible=visibleStops();
            int at=stopScroll+row;
            if(at>=0 && at<visible.size())stopReorderTo=visible.get(at);
            return true;
        }
        if(helpDrag>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateHsvControl(helpDrag,click.x(),click.y());
            return true;
        }
        if(softnessDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateGradientSoftness(click.x());return true;
        }
        if(weightDrag>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if(weightDragInline)changeWeightInline(weightDrag,click.x());
            else changeWeight(weightDrag,click.x());
            return true;
        }
        if(stopScrollbarDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateStopScroll(click.y());return true;
        }
        if (gradientEditorOpen) return true;
        if(sliderDrag>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateSlider(sliderDrag,click.x());return true;
        }
        if(cameraDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            TerrainMorphClient.movePaintCursor(click.x(),click.y());
            return true;
        }
        return super.mouseDragged(click,dx,dy);
    }
    @Override public boolean mouseReleased(Click click) {
        if(maskDialog!=null && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {maskScrollGrab=-1;return true;}
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if(heightMaskDrag>=0) {completeHeightMaskSlider();return true;}
            if(toolScrollbarDrag || settingsScrollbarDrag || recentScrollbarDrag){
                toolScrollbarDrag=false;settingsScrollbarDrag=false;recentScrollbarDrag=false;return true;
            }
            if(stopReorderFrom>=0) {
                int from=stopReorderFrom,to=stopReorderTo;
                stopReorderFrom=-1;stopReorderTo=-1;
                if(from!=to) {
                    int delta=to-from;
                    moveGradientStop(from,delta);
                }
                return true;
            }
            if(helpDrag>=0){helpDrag=-1;refresh();return true;}
            if(softnessDrag) {
                softnessDrag=false;
                send("terrainfx gradient softness "+gradientSoftness);
                savePreferences();
            }
            if(weightDrag>=0) {sendGradientWeights();savePreferences();weightDrag=-1;weightDragInline=false;}
            stopScrollbarDrag=false;
            if(sliderDrag>=0) {sendSlider(sliderDrag);savePreferences();}
            sliderDrag=-1;releaseCameraCursor();
        }
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_RIGHT) TerrainMorphClient.stopPaint();
        if (anyModalOpen()) return true;
        return super.mouseReleased(click);
    }
    private boolean textInputActive() {
        return (search != null && search.isFocused()) || (rightSearch != null && rightSearch.isFocused())
                || (presetName != null && presetName.isFocused());
    }
    @Override public void tick() {
        
        
        if (client == null) return;
        long handle = client.getWindow().getHandle();
        
        if (cursorCaptured && (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE
                || GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS)) {
            releaseCameraCursor();
        }
        if (GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) != GLFW.GLFW_PRESS)
            TerrainMorphClient.stopPaint();
        if (client.player == null) return;
        releaseMovement();
    }
    private void releaseMovement() {
        if (client==null) return;
        client.options.forwardKey.setPressed(false); client.options.backKey.setPressed(false);
        client.options.leftKey.setPressed(false);client.options.rightKey.setPressed(false);
        client.options.jumpKey.setPressed(false);client.options.sneakKey.setPressed(false);
    }
    @Override public boolean shouldPause() { return false; }
    @Override public void removed() { gradientCandidateCache.clear(); blockPickerCatalog.clear(); itemIconCache.clear(); EditorRenderMetrics.disable(); EditorGpuBlitTimer.close(); releaseCameraCursor(); releaseMovement(); EditorWorldViewportTarget.release(client); EditorFreeCamera.deactivate(client); TerrainMorphClient.stopPaint(); savePreferences(); super.removed(); }
    private boolean altDown() {
        if(client==null)return false;
        long handle=client.getWindow().getHandle();
        return GLFW.glfwGetKey(handle,GLFW.GLFW_KEY_LEFT_ALT)==GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle,GLFW.GLFW_KEY_RIGHT_ALT)==GLFW.GLFW_PRESS;
    }
    private boolean controlDown() {
        if (client == null) return false;
        long handle = client.getWindow().getHandle();
        return GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    @Override public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_F9 && controlDown()) {
            EditorRenderMetrics.toggle();
            if (!EditorRenderMetrics.isEnabled()) EditorGpuBlitTimer.close();
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_F10 && controlDown()) {
            EditorWorldViewportTarget.cycleRenderScale();
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_F8) {
            // The smaller 3D target is the default. Ctrl+F8 switches back
            // to the full-window fallback for visual and FPS comparisons.
            if (!controlDown()) return true;
            boolean enabled = !EditorWorldViewportTarget.isEnabled();
            EditorWorldViewportTarget.setEnabled(client, enabled);
            return true;
        }
        if(hsvEyedropperActive && input.key()==GLFW.GLFW_KEY_ESCAPE) {
            hsvEyedropperActive=false;refresh();return true;
        }
        if(optionMenuKind!=null){
            if(input.key()==GLFW.GLFW_KEY_ESCAPE){optionMenuKind=null;refreshLayout();}
            return true;
        }
        if(maskDialog!=null) {
            if(maskSearch!=null && maskSearch.isFocused() && input.key()!=GLFW.GLFW_KEY_ESCAPE)
                return maskSearch.keyPressed(input);
            if(input.key()==GLFW.GLFW_KEY_ESCAPE)closeMaskDialog();
            return true;
        }
        if (gradientEditorOpen) {
            if (input.key()==GLFW.GLFW_KEY_ESCAPE) {
                gradientEditorOpen=false;refreshLayout();return true;
            }
            if (presetName != null && presetName.isFocused()) return presetName.keyPressed(input);
            if (controlDown() && altDown() && input.key()==GLFW.GLFW_KEY_Z) {undoPalette();return true;}
            if (controlDown() && altDown() && input.key()==GLFW.GLFW_KEY_Y) {redoPalette();return true;}
            if (input.key()==GLFW.GLFW_KEY_DELETE && !multiSelectedStops.isEmpty())
                removeSelectedGradientStops();
            return true;
        }
        if (natureEnvironmentOpen) {
            if(input.key()==GLFW.GLFW_KEY_ESCAPE){natureEnvironmentOpen=false;refreshLayout();}
            return true;
        }
        if (manualOpen) {
            if(rebindAction!=null) {
                if(input.key()==GLFW.GLFW_KEY_ESCAPE){rebindAction=null;return true;}
                int next=input.key();
                if(next>='A' && next<='Z' && next!='G' && next!='I') {
                    boolean alreadyUsed=false;
                    for(String action:SHORTCUT_ACTIONS)
                        if(!action.equals(rebindAction) && shortcutKeys.get(action)==next)alreadyUsed=true;
                    if(alreadyUsed)rebindMessage="Эта клавиша уже занята. Выбери другую.";
                    else {shortcutKeys.put(rebindAction,next);rebindMessage="Сочетание сохранено.";
                        rebindAction=null;savePreferences();}
                } else rebindMessage="Используй свободную букву A–Z (кроме G и I).";
                return true;
            }
            if (input.key()==GLFW.GLFW_KEY_ESCAPE) {
                manualOpen=false;manualToolIndex=-1;refreshLayout();
            }
            return true;
        }
        
        if (altDown() && !controlDown() && !textInputActive()) {
            int key=input.key();
            if(matchesShortcut("help",key)) {manualOpen=true;manualPage=0;return true;}
            if(matchesShortcut("nature",key)) {changeCategory("Природа");return true;}
            if(matchesShortcut("presets",key)) {
                rememberToolMaterials();category="Кисти";tool="gradient_brush";
                activateToolMaterials();syncToolMaterials();send("terrainfx studio gradient_brush");
                gradientEditorOpen=false;settingsScroll=0;refresh();return true;
            }
            if(matchesShortcut("color",key)) {manualOpen=true;manualPage=6;refreshLayout();return true;}
            if(matchesShortcut("import",key)) {cycleImportMode();refresh();return true;}
            if(matchesShortcut("preview",key)) {rightPanel="help";refresh();return true;}
            if(matchesShortcut("worldview",key)) {cycleWorldPreview();return true;}
            if(matchesShortcut("compare",key)) {toggleWorldComparison();return true;}
            if(matchesShortcut("sample",key)) {sampleNearbyPalette();return true;}
            if(matchesShortcut("balance",key)) {equalPaletteWeights();return true;}
            if(matchesShortcut("audit",key)) {manualOpen=true;manualPage=6;refreshLayout();return true;}
            if(matchesShortcut("pattern",key)) {
                if(category.equals("Природа")) {natureSeed=(natureSeed+1)%10000;
                    send("terrainfx nature seed "+natureSeed);rememberCurrentNatureProfile();refresh();}
                return true;
            }
        }
        
        
        
        if (input.key() == GLFW.GLFW_KEY_SPACE && !textInputActive()) return true;
        if (controlDown() && !textInputActive() && client!=null &&
                (GLFW.glfwGetKey(client.getWindow().getHandle(), GLFW.GLFW_KEY_LEFT_ALT)==GLFW.GLFW_PRESS ||
                 GLFW.glfwGetKey(client.getWindow().getHandle(), GLFW.GLFW_KEY_RIGHT_ALT)==GLFW.GLFW_PRESS) &&
                (input.key()==GLFW.GLFW_KEY_Z || input.key()==GLFW.GLFW_KEY_Y)) {
            if(input.key()==GLFW.GLFW_KEY_Z)undoPalette();else redoPalette();
            return true;
        }
        if(input.key()==GLFW.GLFW_KEY_B && !controlDown() && !textInputActive()) {
            sampleWorldBlock(); return true;
        }
        if (controlDown() && (input.key() == GLFW.GLFW_KEY_Z || input.key() == GLFW.GLFW_KEY_Y)
                && !textInputActive()) {
            
            if(TerrainMorphClient.paintBusy())return true;
            TerrainMorphClient.finishBeforeHistory();
            send(input.key() == GLFW.GLFW_KEY_Z ? "terrainfx undo" : "terrainfx redo");
            return true;
        }
        
        if (input.key() == GLFW.GLFW_KEY_I && !controlDown()
                && !textInputActive()) {
            invertCamera = !invertCamera;
            savePreferences();
            return true;
        }
        if (input.key()==261  && !textInputActive() && !multiSelectedStops.isEmpty()) {
            removeSelectedGradientStops();return true;
        }
        if (input.key()==GLFW.GLFW_KEY_G && !textInputActive()) {close();return true;}
        if (input.key()==GLFW.GLFW_KEY_ESCAPE) {close();return true;}
        return super.keyPressed(input);
    }
    @Override public void renderBackground(DrawContext context,int mouseX,int mouseY,float delta) { }
    
    private void drawBookFrame(DrawContext context,int x,int y,int w,int h,boolean spine) {
        EditorBookRenderer.frame(context,x,y,w,h,spine);
    }

    private void drawRecommendedMaterialRibbon(DrawContext context,int x,int y,int width,int barHeight) {
        if(width<=0 || barHeight<=0)return;
        if(helpMatches.isEmpty()) {
            context.fill(x,y,x+width,y+barHeight,EditorPalette.RAISED);
            return;
        }
        int[] colors=new int[helpMatches.size()];
        for(int i=0;i<colors.length;i++)colors[i]=0xFF000000|actualColor(helpMatches.get(i).id());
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

    private void drawGradientMaterialRibbon(DrawContext context,int x,int y,int width,int barHeight) {
        if(width<=0 || barHeight<=0)return;
        if(gradientStops.isEmpty() || gradientStops.size()!=gradientWeights.size()) {
            context.fill(x,y,x+width,y+barHeight,EditorPalette.RAISED);
            return;
        }
        int[] colors=new int[gradientStops.size()];
        for(int i=0;i<colors.length;i++)colors[i]=0xFF000000|actualColor(gradientStops.get(i));
        for(int px=0;px<width;px+=2) {
            double t=(px+0.5)/(double)width;
            int index=ru.gravityforest.terrainmorph.core.GradientDither.indexAtProgress(
                    t,gradientWeights,gradientSoftness,px*3,0,0);
            context.fill(x+px,y,x+Math.min(width,px+2),y+barHeight,colors[index]);
        }
        for(int q=0;q<=4;q++) {
            int xx=x+(int)Math.round(q*width/4.0);
            context.fill(xx,y-1,xx+1,y+barHeight+1,0x88ACD4CF);
        }
    }

    private void renderInlineGradient(DrawContext context) {
        if(!gradientTool())return;
        clampGradientListScroll();
        int x=gradientInnerX(),w=gradientInnerWidth(),head=gradientPanelY();
        context.fill(x,head-3,x+w,head-2,BORDER);
        drawFittedReadableText(context,"ГРАДИЕНТ · "+gradientStops.size(),
                x,head,w-22,ACCENT,0.82f);
        // A single left-to-right transition across the complete ordered gradient.
        drawGradientTransitionPreview(context,x,head+36,w,10);
        int top=gradientRowsY(),bottom=gradientRowsBottom();
        if(bottom<=top)return;
        context.fill(x,top-1,x+w,top,BOOK_GOLD);
        if(!gradientAdvancedOpen && gradientStops.isEmpty()) {
            drawWrappedPanelText(context,"Палитра пуста. Нажми «+ Блок».",
                    x+2,top+7,w-6,Math.min(bottom,top+51),MUTED);
        }
        int count=gradientEntryCount();
        for(int row=0;row<gradientVisibleRows();row++) {
            int index=gradientListScroll+row;
            if(index>=count)break;
            int y=gradientListRowY(index);
            if(y+GRADIENT_INLINE_ROW>bottom)break;
            context.fill(x,y,x+w-4,y+GRADIENT_INLINE_ROW-2,(row&1)==0?PANEL_ALT:PANEL);
            if(gradientAdvancedOpen)continue;
            String id=gradientStops.get(index);
            Identifier blockId=Identifier.tryParse(id);
            if(blockId!=null && Registries.BLOCK.containsId(blockId))context.drawItem(itemIcon(id),x+1,y+2);
            int percent=index<gradientWeights.size()?gradientWeights.get(index):0;
            int controlsX=GradientPanelLayout.controlsX(x,w);
            // Native 1:1 text: never shrink a wide block name into blurry 0.6x glyphs.
            drawFittedReadableText(context,blockLabel(id),x+20,y+5,
                    Math.max(12,controlsX-x-23),WHITE,1.0f);
            int barX=GradientPanelLayout.barX(toolX());
            int barW=GradientPanelLayout.barWidth(toolW());
            int barY=y+GradientPanelLayout.BAR_OFFSET_Y;
            context.fill(barX,barY,barX+barW,barY+3,EditorPalette.RAISED);
            context.fill(barX,barY,barX+(int)Math.round(barW*percent/100.0),barY+3,ACCENT);
            drawReadableText(context,textRenderer,percent+"%",barX+barW+4,y+GradientPanelLayout.PERCENT_OFFSET_Y,MUTED);
        }
        if(count>gradientVisibleRows()) {
            int trackX=x+w-3,trackY=top+2,trackH=Math.max(10,bottom-top-5);
            int thumbH=Math.max(12,(int)Math.round(trackH*(gradientVisibleRows()/(double)count)));
            int thumbY=trackY+(int)Math.round((trackH-thumbH)*gradientListScroll/(double)maxGradientListScroll());
            context.fill(trackX,trackY,trackX+3,trackY+trackH,EditorPalette.BORDER);
            context.fill(trackX,thumbY,trackX+3,thumbY+thumbH,ACCENT);
        }
    }

    private void renderGradientPopupForeground(DrawContext context,int mouseX,int mouseY,float delta) {
        if (!gradientEditorOpen) return;
        drawBookFrame(context,gradientPopupX()-4,5,gradientPopupWidth()+8,height-9,true);
        int px=gradientPopupX(),panelW=gradientPopupWidth();
        if (gradientEditorOpen) {
        px=gradientPopupX();panelW=gradientPopupWidth();
        drawReadableText(context,textRenderer,"ГРАДИЕНТ · "+activeStopCount()+"/"+gradientStops.size(),
                px+7,103,ACCENT);
        List<Integer> visible=visibleStops();
        for(int i=0;i<visibleStopRows();i++) {
            int at=stopScroll+i;
            if(at>=visible.size())break;
            int index=visible.get(at);
            String id=gradientStops.get(index);
            Identifier parsed=Identifier.tryParse(id);
            int sy=stopListY()+i*STOP_ROW;
            if(multiSelectedStops.contains(id))context.fill(px+3,sy,px+6,sy+23,ACCENT);
            if(stopReorderFrom==index || stopReorderTo==index)context.fill(px+5,sy+18,px+panelW-15,sy+20,ACCENT);
            if(parsed!=null && Registries.BLOCK.containsId(parsed))
                context.drawItem(itemIcon(parsed.toString()),px+7,sy+2);
            int percent=index<gradientWeights.size()?gradientWeights.get(index):0;
            drawReadableText(context, textRenderer,Text.literal(percent+"%"),px+panelW-29,sy+4,
                    gradientEnabled(id)?ACCENT:EditorPalette.WARNING);
            int barLeft=px+25,barRight=px+panelW-72,barY=sy+23;
            context.fill(barLeft,barY,barRight,barY+4,EditorPalette.RAISED);
            int fill=barLeft+(int)Math.round((barRight-barLeft)*percent/100.0);
            context.fill(barLeft,barY,fill,barY+4,gradientEnabled(id)?EditorPalette.ACCENT:EditorPalette.ACCENT_DEEP);
        }
        context.fill(px+panelW-10,stopTrackY,px+panelW-5,stopTrackY+stopTrackH,EditorPalette.RAISED);
        int scrollMax=maxStopScroll();
        int thumb=Math.max(15,(int)Math.round(stopTrackH*(visibleStopRows()/(double)Math.max(visibleStopRows(),visible.size()))));
        int thumbTop=stopTrackY+(scrollMax==0?0:(int)Math.round((stopTrackH-thumb)*stopScroll/(double)scrollMax));
        context.fill(px+panelW-10,thumbTop,px+panelW-5,thumbTop+thumb,EditorPalette.ACCENT);
        int softnessY = gradientSoftnessY();
        drawReadableText(context, textRenderer, "Плавность", px+10, softnessY, WHITE);
        String value = gradientSoftness+"%";
        drawReadableText(context, textRenderer, value, px+panelW-10-textRenderer.getWidth(value), softnessY, ACCENT);
        int softBarLeft=px+10,softBarRight=px+panelW-10,softBarY=softnessY+13;
        context.fill(softBarLeft,softBarY,softBarRight,softBarY+4,EditorPalette.RAISED);
        int softKnob=softBarLeft+(int)Math.round(gradientSoftness/100.0*(softBarRight-softBarLeft));
        context.fill(softBarLeft,softBarY,softKnob,softBarY+4,EditorPalette.ACCENT);
        context.fill(softKnob-2,softBarY-2,softKnob+2,softBarY+6,ACCENT);
        int stripeY=gradientPreviewY();
        if(stripeY+17<height-7 && !gradientStops.isEmpty()) {
            List<String> active = new ArrayList<>();
            List<Integer> weights = new ArrayList<>();
            for(int i=0;i<gradientStops.size() && i<gradientWeights.size();i++) {
                if(gradientEnabled(gradientStops.get(i))) {
                    active.add(gradientStops.get(i));weights.add(gradientWeights.get(i));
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
                    context.fill(cursor,stripeY,next,stripeY+6,0xFF000000|actualColor(active.get(i)));
                    cursor=next;
                }
                
                
                if(active.size()>1) {
                    int[] ideal=idealPreview(actualColor(active.get(0)),actualColor(active.get(active.size()-1)),trackWidth);
                    for(int step=0;step<ideal.length;step++)
                        context.fill(trackLeft+step,stripeY+9,trackLeft+step+1,stripeY+14,0xFF000000|ideal[step]);
                }
                
                int available=Math.max(0,height-stripeY-30);
                int gridRows=Math.min(8,available/9);
                if(gridRows>=2){
                    int gridCols=Math.max(14,Math.min(28,trackWidth/8));
                    int cell=Math.max(1,trackWidth/gridCols);
                    context.fill(trackLeft-1,stripeY+17,trackLeft+trackWidth+1,
                            stripeY+19+gridRows*9,BOOK_GOLD);
                    ru.gravityforest.terrainmorph.core.PalettePatchPreview.Prepared distribution =
                            ru.gravityforest.terrainmorph.core.PalettePatchPreview.prepare(
                                    normalized, Math.max(4,previewPatchSize),natureSeed,previewTerrain);
                    int[] materialColors = new int[active.size()];
                    for (int i = 0; i < active.size(); i++) materialColors[i] =
                            0xFF000000 | actualColor(active.get(i));
                    for(int r=0;r<gridRows;r++)for(int c=0;c<gridCols;c++){
                        int pick=distribution.pick(c,r);
                        if(pick<0||pick>=active.size())continue;
                        int ax=trackLeft+c*cell;
                        context.fill(ax,stripeY+19+r*9,
                                c==gridCols-1?trackLeft+trackWidth:ax+cell,
                                stripeY+28+r*9,materialColors[pick]);
                    }
                    if(stripeY+30+gridRows*9<height-5)
                        drawReadableText(context,textRenderer,"МАТЕРИАЛЫ · ПЯТНА",trackLeft,stripeY+21+gridRows*9,MUTED);
                }
            }
        }
        }
        if (optionMenuKind==null && maskDialog==null) {
            for (ButtonWidget button : gradientModalButtons)
                if (button.visible) button.render(context,mouseX,mouseY,delta);
            if (presetName!=null && presetName.visible) presetName.render(context,mouseX,mouseY,delta);
            drawCompactLabels(context);
        }
    }

    private boolean shiftTooltipActive() {
        if (client == null || anyModalOpen()) return false;
        long handle = client.getWindow().getHandle();
        boolean shift = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
        if (!shift) return false;
        double scale = client.getWindow().getScaleFactor();
        double x = client.mouse.getX() / scale, y = client.mouse.getY() / scale;
        if (!isWorld(x, y)) return true;
        for (HelpTip tip : helpTips) {
            if (x >= tip.x() && x < tip.x() + tip.w()
                    && y >= tip.y() && y < tip.y() + tip.h()) return true;
        }
        return false;
    }

    public void updateCameraForWorldFrame() {
        long frameTime = System.nanoTime();
        if (client != null) {
            updateCameraLook();
            double elapsed = lastFreeCameraFrame == 0 ? 0.0 : Math.clamp((frameTime - lastFreeCameraFrame) * 1.0e-9, 0.0, 0.05);
            EditorFreeCamera.updateFrame(client, !anyModalOpen() && !textInputActive(), cameraFlySpeed, elapsed, shiftTooltipActive());
        }
        lastFreeCameraFrame = frameTime;
    }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        EditorRenderMetrics.beginGui();
        EditorViewport.Area viewport = EditorViewport.area(width, height);
        int leather = EditorPalette.BACKDROP;
        context.fill(0,0,viewport.left(),height,leather);
        context.fill(viewport.right(),0,width,height,leather);
        context.fill(viewport.left(),0,viewport.right(),viewport.top(),leather);
        context.fill(viewport.left(),viewport.bottom(),viewport.right(),height,leather);
        context.fill(viewport.left()-1,viewport.top()-1,viewport.left(),viewport.bottom()+1,BORDER);
        context.fill(viewport.right(),viewport.top()-1,viewport.right()+1,viewport.bottom()+1,BORDER);
        context.fill(viewport.left(),viewport.top()-1,viewport.right(),viewport.top(),BORDER);
        context.fill(viewport.left(),viewport.bottom(),viewport.right(),viewport.bottom()+1,BORDER);
        if(TerrainMorphClient.paintProgressVisible()) {
            int progress=TerrainMorphClient.paintPercent();
            int barW=Math.min(320,Math.max(160,viewport.right()-viewport.left()-40));
            int px=(viewport.left()+viewport.right()-barW)/2;
            int py=viewport.bottom()-53;
            context.fill(px-9,py-23,px+barW+9,py+22,0xE51A232A);
            context.fill(px-9,py-23,px+barW+9,py-21,BOOK_GOLD);
            drawFittedReadableText(context,"Применение кисти: "+progress+"%",
                    px,py-15,barW,WHITE,0.92f);
            context.fill(px,py+2,px+barW,py+12,EditorPalette.RAISED);
            context.fill(px,py+2,px+(int)(barW*(progress/100.0)),py+12,EditorPalette.ACCENT);
        }
        int lx = toolX();
        
        boolean hasColorOption = category.equals("Цвет") && (tool.equals("harmony") || tool.equals("temperature") || tool.equals("saturation"));
        int extra = category.equals("Природа") ? 52 : tool.equals("temperature") ? 62
                : hasColorOption || isNeighborTool() && !tool.equals("blend_scatter") ? 44 : 25;
        int bottom = Math.min(height - 4, category.equals("Маски") ? 207 : actionsY() + extra);
        drawBookFrame(context,listX()-3,5,listW()+4,height-10,false);
        drawBookFrame(context,toolX()-5,5,toolW()+7,height-10,true);
        // Keep the entire section title on one line, even with a wider Cyrillic font.
        drawToolListHeading(context,"ИНСТРУМЕНТЫ",listX()+3,14,Math.max(8,listW()-10));
        context.fill(listX()+3,30,listX()+listW()-8,31,BOOK_GOLD);
        drawReadableText(context,textRenderer,
                textRenderer.trimToWidth("TerraIDE 0.7.73",Math.max(60,toolW()-34)),toolX()+4,13,WHITE);
        int titleWidth=Math.max(28,toolW()-12);
        drawFittedReadableText(context,toolName(),toolX()+4,26,titleWidth,ACCENT,1.0f);
        drawScaledReadableText(context,"ОБЩИЕ",toolX()+4,parameterTop()-16,MUTED,0.82f);
        if(activeSliders().length>commonSliderCount()) {
            int divider=toolSectionTop()-10;
            if(divider>125&&divider<historyTop()-8){
                context.fill(toolX()+4,divider,toolX()+toolW()-5,divider+1,BORDER);
                drawScaledReadableText(context,textRenderer.trimToWidth("ПАРАМЕТРЫ ИНСТРУМЕНТА",Math.max(60,toolW()-12)),toolX()+4,divider+3,MUTED,0.84f);
            }
        }
        int yTop = parameterTop();
        context.fill(lx + 2, yTop - 7, lx + toolW() - 1, yTop - 6, EditorPalette.ACTIVE);
        for (int row = 0; row < activeSliders().length; row++) {
            int type = activeSliders()[row];
            int y = sliderY(row);
            if(y<parameterTop() || y+SLIDER_ROW>historyTop()-5)continue;
            if(row>=commonSliderCount() && (y<toolSectionTop() || y+SLIDER_ROW>toolSectionBottom()))continue;
            String value = sliderValue(type);
            int valueWidth = textRenderer.getWidth(EditorFont.body(value));
            int labelWidth = Math.max(20, sliderWidth() - valueWidth - 12);
            String name = sliderName(type);
            drawFittedReadableText(context,name,sliderLeft(),y,labelWidth,WHITE,1.0f);
            drawReadableText(context,textRenderer,value,
                    sliderLeft() + sliderWidth() - valueWidth, y, ACCENT);
            int barY = y + EditorSliderLayout.BAR_OFFSET;
            context.fill(sliderLeft(), barY, sliderLeft() + sliderWidth(), barY + EditorSliderLayout.BAR_HEIGHT, EditorPalette.RAISED);
            int knob = sliderLeft() + (int)Math.round(sliderProgress(type) * sliderWidth());
            context.fill(sliderLeft(), barY, knob, barY + EditorSliderLayout.BAR_HEIGHT, EditorPalette.ACCENT);
            context.fill(knob - 2, barY - 2, knob + 2, barY + 5, ACCENT);
        }
        if (biomeMode() && actionsY()+3<height-125) {
            int textX=lx+4;
            int textWidth=Math.max(16,toolW()-17);
            int textBottom=toolSectionBottom();
            if(actionsY()+11<=textBottom)
                drawFittedReadableText(context,"РЕЗУЛЬТАТ СМЕНЫ БИОМА",
                        textX,actionsY()+2,textWidth,ACCENT,1.0f);
            int infoY=actionsY()+25;
            if(infoY+9<=textBottom) {
                int nextY=drawWrappedPanelText(context,EditorOperationFeedback.biomeFeedback(),
                        textX,infoY,textWidth,textBottom,MUTED);
                drawWrappedPanelText(context,"Проверка: F3 → Biome · Ctrl+Z не отменяет",
                        textX,nextY+2,textWidth,textBottom,ACCENT);
            }
        }
        
        renderInlineGradient(context);
        if(maxToolScroll()>0){
            int top=listScrollbarTop(),track=listScrollbarHeight(),visible=Math.max(1,height-44);
            int thumb=Math.max(12,Math.min(track,(int)Math.round(track*visible/(double)(visible+maxToolScroll()))));
            int sy=top+(int)Math.round((track-thumb)*toolListScroll/(double)maxToolScroll());
            context.fill(listX()+listW()-6,top,listX()+listW()-3,top+track,EditorPalette.BORDER);
            context.fill(listX()+listW()-6,sy,listX()+listW()-3,sy+thumb,ACCENT);
        }
        if(maxSettingsScroll()>0 && settingsScrollbarHeight()>0){
            int top=settingsScrollbarTop(),track=settingsScrollbarHeight();
            int visible=Math.max(1,toolSectionBottom()-toolSectionTop());
            int thumb=Math.max(12,Math.min(track,(int)Math.round(track*visible/(double)(visible+maxSettingsScroll()))));
            int sy=top+(int)Math.round((track-thumb)*settingsScroll/(double)maxSettingsScroll());
            context.fill(toolX()+toolW()-8,top,toolX()+toolW()-5,top+track,EditorPalette.BORDER);
            context.fill(toolX()+toolW()-8,sy,toolX()+toolW()-5,sy+thumb,ACCENT);
        }
        
        int reportY=historyTop();
        context.fill(toolX()+1,reportY,toolX()+toolW(),height-5,PANEL_ALT);
        context.fill(toolX()+3,reportY+1,toolX()+toolW()-3,reportY+2,BORDER);
        String status=OPERATIONS.currentIndex()<0?"НАЧАЛО":
                "№ "+(OPERATIONS.currentIndex()+1)+" / "+OPERATIONS.size();
        drawScaledReadableText(context,"ИСТОРИЯ",toolX()+5,reportY+6,ACCENT,0.84f);
        drawScaledReadableText(context,status,toolX()+5,reportY+17,MUTED,0.80f);
        int historyRows=historyRows();
        int maxLogScroll=Math.max(0,OPERATIONS.size()-historyRows);
        operationScroll=Math.clamp(operationScroll,0,maxLogScroll);
        for(int row=0;row<historyRows;row++){
            int index=OPERATIONS.size()-1-operationScroll-row;
            if(index<0)break;
            OperationTimeline.Action op=OPERATIONS.get(index);
            int yy=reportY+31+row*14;
            if(index==OPERATIONS.currentIndex())context.fill(toolX()+4,yy-2,
                    toolX()+toolW()-13,yy+12,EditorPalette.RAISED);
            int color=OPERATIONS.isApplied(index)?WHITE:EditorPalette.MUTED;
            drawFittedReadableText(context,op.abbreviation(),toolX()+8,yy,
                    Math.max(20,toolW()-31-textRenderer.getWidth(EditorFont.body(String.valueOf(op.changedBlocks())))),
                    color,1.0f);
            String qty=String.valueOf(op.changedBlocks());
            drawReadableText(context,textRenderer,qty,toolX()+toolW()-17-textRenderer.getWidth(EditorFont.body(qty)),yy,
                    index==OPERATIONS.currentIndex()?ACCENT:color);
        }
        int trackTop=reportY+30,trackH=historyRows*14;
        context.fill(toolX()+toolW()-10,trackTop,toolX()+toolW()-6,trackTop+trackH,EditorPalette.RAISED);
        int thumbH=Math.max(9,(int)Math.round(trackH*historyRows/(double)Math.max(historyRows,OPERATIONS.size())));
        int thumbY=trackTop+(maxLogScroll==0?0:(int)Math.round((trackH-thumbH)*operationScroll/(double)maxLogScroll));
        context.fill(toolX()+toolW()-10,thumbY,toolX()+toolW()-6,thumbY+thumbH,ACCENT);
        
        int px=rx(), panelW=pw();
        int buttonsBottom=gradientEditorOpen?gradientPreviewY()+19:height-8;
        int panelBottom=height-4;
        drawBookFrame(context,px-3,5,panelW+5,panelBottom-5,true);
        if (rightPanel.equals("masks")) {
            String maskSummary="МАСКА: "+(sourceMask.equals(SourceBlockMask.ONLY)?"только":"исключить")+" ("+sourceBlocks.size()+")";
            drawFittedReadableText(context,maskSummary,px+7,34,panelW-15,ACCENT,1.0f);
        }
        
        px=rx();panelW=pw();
        if(rightPanel.equals("masks")) {
            int textX=px+9;
            int textWidth=Math.max(20,panelW-20);
            drawFittedReadableText(context,"МАСКА ПО БЛОКУ",textX,52,textWidth,ACCENT,0.92f);
            if(heightMaskEnabled) {
                int sx=px+9,sw=Math.max(20,panelW-18);
                drawFittedReadableText(context,"Нижняя Y: " + natureMinY,
                        textX,MaskPageLayout.LOWER_LABEL_Y,textWidth,WHITE,0.86f);
                context.fill(sx,MaskPageLayout.LOWER_SLIDER_Y,sx+sw,MaskPageLayout.LOWER_SLIDER_Y+5,EditorPalette.RAISED);
                int minX=sx+(int)Math.round(sw*(natureMinY+64)/384.0);
                context.fill(sx,MaskPageLayout.LOWER_SLIDER_Y,minX,MaskPageLayout.LOWER_SLIDER_Y+5,EditorPalette.ACCENT);
                context.fill(minX-2,MaskPageLayout.LOWER_SLIDER_Y-4,minX+2,MaskPageLayout.LOWER_SLIDER_Y+10,ACCENT);
                drawFittedReadableText(context,"Верхняя Y: " + natureMaxY,
                        textX,MaskPageLayout.UPPER_LABEL_Y,textWidth,WHITE,0.86f);
                context.fill(sx,MaskPageLayout.UPPER_SLIDER_Y,sx+sw,MaskPageLayout.UPPER_SLIDER_Y+5,EditorPalette.RAISED);
                int maxX=sx+(int)Math.round(sw*(natureMaxY+64)/384.0);
                context.fill(sx,MaskPageLayout.UPPER_SLIDER_Y,maxX,MaskPageLayout.UPPER_SLIDER_Y+5,EditorPalette.ACCENT);
                context.fill(maxX-2,MaskPageLayout.UPPER_SLIDER_Y-4,maxX+2,MaskPageLayout.UPPER_SLIDER_Y+10,ACCENT);
            }
            clampMaskSelectedScroll();
            int listTop=maskSelectedListTop();
            // The selection count is already displayed in the mask header.
            // Give the entire area below the Y controls to the selected-block list.
            context.fill(textX,listTop-9,textX+textWidth,listTop-8,BORDER);
            int listBottom=maskSelectedListBottom();
            int listBoxY=listTop+16;
            int listBoxH=Math.max(34,listBottom-listBoxY);
            int listBoxX=textX;
            int listBoxW=textWidth;
            drawFittedReadableText(context,"Блоки маски",textX,listTop,textWidth,ACCENT,0.88f);
            context.fill(listBoxX,listBoxY,listBoxX+listBoxW,listBoxY+listBoxH,0x3A101A22);
            context.fill(listBoxX,listBoxY,listBoxX+listBoxW,listBoxY+1,BORDER);
            context.fill(listBoxX,listBoxY+listBoxH-1,listBoxX+listBoxW,listBoxY+listBoxH,BORDER);
            context.fill(listBoxX,listBoxY,listBoxX+1,listBoxY+listBoxH,BORDER);
            context.fill(listBoxX+listBoxW-1,listBoxY,listBoxX+listBoxW,listBoxY+listBoxH,BORDER);
            java.util.List<String> entries=maskSelectedEntries();
            int innerX=listBoxX+4;
            int innerW=Math.max(24,listBoxW-8);
            int rowHeight=19;
            int visibleRows=maskSelectedListRows();
            int contentX=innerX;
            int contentW=innerW;
            boolean showScrollbar=entries.size()>visibleRows;
            if(showScrollbar) contentW-=8;
            if(entries.isEmpty()) {
                drawFittedReadableText(context,"Здесь появится список",contentX,listBoxY+8,contentW,EditorPalette.MUTED,0.82f);
                drawFittedReadableText(context,"выбранных блоков маски.",contentX,listBoxY+22,contentW,EditorPalette.MUTED,0.82f);
            } else {
                int start=maskSelectedScroll;
                int end=Math.min(entries.size(),start+visibleRows);
                for(int i=start;i<end;i++) {
                    int rowY=listBoxY+4+(i-start)*rowHeight;
                    String id=entries.get(i);
                    if(((i-start)&1)==0) context.fill(contentX,rowY-1,contentX+contentW,rowY+17,0x22141E26);
                    Identifier parsed=Identifier.tryParse(id);
                    if(parsed!=null && Registries.BLOCK.containsId(parsed)) context.drawItem(itemIcon(id),contentX+1,rowY+1);
                    String label=blockLabel(id);
                    drawFittedReadableText(context,label,contentX+23,rowY+2,contentW-25,WHITE,0.84f);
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
                int maskThumbY=maskTrackY+(maskMaxScroll==0?0:(int)Math.round(maskThumbTravel*(maskSelectedScroll/(double)maskMaxScroll)));
                context.fill(maskTrackX,maskThumbY,maskTrackX+3,maskThumbY+maskThumbH,ACCENT);
            }
        }
        if (rightPanel.equals("help"))drawHelpWheel(context);
        if (rightPanel.equals("settings")) {
            if(!gradientStops.isEmpty()) {
                PerceptualPalette.Audit quality=auditPalette();
                drawReadableText(context, textRenderer, "ΔOK max "+String.format(Locale.ROOT,"%.3f",quality.largestJump()),px+8,356,ACCENT);
                drawFittedReadableText(context,quality.verdict(),px+8,370,panelW-16,MUTED,1.0f);
            }
        }
        if (gradientEditorOpen && !paletteNotice.isBlank()) {
            String brief=paletteNotice;
            if(textRenderer.getWidth(brief)>panelW-14)
                brief=textRenderer.trimToWidth(brief,panelW-26)+"…";
            int noteY=gradientPreviewY()+18;
            if(noteY+11<height-5) drawReadableText(context, textRenderer,brief,px+7,noteY,ACCENT);
        }
        if (rightPanel.equals("presets")) {
            drawWrappedPanelText(context,presetMessage,px+6,335,panelW-13,
                    Math.min(height-8,399),ACCENT);
        }
        
        lockBackgroundWidgets();
        super.render(context,mouseX,mouseY,delta);
        drawCompactLabels(context);
        if("masks".equals(rightPanel)) {
            // The button is clickable as before, but its checkbox has a reserved area.
            int buttonX=rx()+7;
            int checkX=buttonX+11,checkY=MaskPageLayout.HEIGHT_BUTTON_Y+7;
            context.fill(checkX,checkY,checkX+10,checkY+10,BOOK_GOLD);
            context.fill(checkX+1,checkY+1,checkX+9,checkY+9,PANEL);
            if(heightMaskEnabled) {
                context.fill(checkX+2,checkY+4,checkX+5,checkY+7,EditorPalette.ACCENT);
                context.fill(checkX+5,checkY+2,checkX+8,checkY+7,EditorPalette.ACCENT);
            }
            int labelX=buttonX+32;
            int labelWidth=Math.max(15,pw()-53);
            drawFittedReadableText(context,"Ограничение",labelX,
                    MaskPageLayout.HEIGHT_BUTTON_Y+3,labelWidth,WHITE,0.88f);
            drawFittedReadableText(context,"высоты Y",labelX,
                    MaskPageLayout.HEIGHT_BUTTON_Y+13,labelWidth,WHITE,0.88f);
        }

        for(RecentBlockWidget entry:recentBlockWidgets){
            ButtonWidget cell=entry.widget();
            int cx=cell.getX(),cy=cell.getY(),cw=cell.getWidth(),ch=cell.getHeight();
            context.fill(cx,cy,cx+cw,cy+ch,paintBlock.equals(entry.id())?EditorPalette.ACTIVE:EditorPalette.PANEL);
            int edge=paintBlock.equals(entry.id())?EditorPalette.ACCENT:BOOK_GOLD;
            context.fill(cx,cy,cx+cw,cy+1,edge);
            context.fill(cx,cy,cx+1,cy+ch,edge);
            context.fill(cx+cw-1,cy,cx+cw,cy+ch,edge);
            context.fill(cx,cy+ch-1,cx+cw,cy+ch,edge);
        }
        
        Identifier paintKey=Identifier.tryParse(paintBlock);
        if(ToolMaterialPolicy.hasExplicitBlockPicker(tool) && paintKey!=null && Registries.BLOCK.containsId(paintKey)) {
            context.drawItem(itemIcon(paintKey.toString()),toolX()+7,42);
        }
        List<String> recentItems=ToolMaterialPolicy.hasExplicitBlockPicker(tool)
                ? new ArrayList<>(RECENT_BLOCKS) : List.of();
        int recentCellWidth=recentCellWidth();
        int from=Math.min(recentPage,recentItems.size());
        for(int i=0;i<recentVisibleCount() && from+i<recentItems.size();i++) {
            Identifier key=Identifier.tryParse(recentItems.get(from+i));
            if(key!=null && Registries.BLOCK.containsId(key)) {
                int itemX=recentRowX()+i*(recentCellWidth+recentGap());
                context.getMatrices().pushMatrix();
                float scale=Math.min(1.0f,(recentCellWidth-2)/16.0f);
                context.getMatrices().translate(itemX+1,recentRowY()+2);
                context.getMatrices().scale(scale,scale);
                context.drawItem(itemIcon(key.toString()),0,0);
                context.getMatrices().popMatrix();
            }
        }
        if(ToolMaterialPolicy.hasExplicitBlockPicker(tool) && maxRecentOffset()>0){
            int trackX=recentTrackX(), trackY=recentTrackY(), trackW=recentTrackW();
            context.fill(trackX,trackY,trackX+trackW,trackY+3,EditorPalette.RAISED);
            int thumb=Math.max(12,(int)Math.round(trackW*(recentVisibleCount()/(double)Math.max(recentVisibleCount(),recentItems.size()))));
            int thumbX=trackX+(maxRecentOffset()==0?0:(int)Math.round((trackW-thumb)*recentPage/(double)maxRecentOffset()));
            context.fill(trackX,trackY,thumbX+thumb,trackY+3,EditorPalette.ACCENT);
            context.fill(thumbX,trackY-1,thumbX+thumb,trackY+4,ACCENT);
        }
        drawVerticalTools(context);
        drawToolGlyphs(context);
        drawTabGlyphs(context);
        drawCategoryIcons(context);

        if(rightPanel.equals("help")) {
            int columns=helpColumns();
            int cellWidth=HsvPanelLayout.cellWidth(pw(),columns);
            for(int slot=0;slot<helpVisibleRows();slot++) {
                int index=helpScroll+slot;
                if(index>=helpMatches.size())break;
                String id=helpMatches.get(index).id();
                int bx=helpCellX(slot),by=helpCellY(slot);
                boolean added=gradientStops.contains(id);
                if(added)context.fill(bx+1,by+1,bx+3,by+HELP_ROW-3,ACCENT);
                Identifier parsed=Identifier.tryParse(id);
                if(parsed!=null && Registries.BLOCK.containsId(parsed))
                    context.drawItem(itemIcon(id),bx+3,by+2);
                boolean sampled=id.equals(sampledHsvBlockId) && wheelStage==sampledHsvStage
                        && chosenHelpRgb()==sampledHsvRgb;
                drawFittedReadableText(context,(sampled?"★ ":added?"✓ ":"")+blockLabel(id),
                        bx+21,by+6,Math.max(8,cellWidth-24),(added||sampled)?ACCENT:WHITE,0.83f);
            }
        }
        renderEditorTip(context,mouseX,mouseY);
        // Gradient palette now renders inline in tool settings.
        if(optionMenuKind!=null){
            context.fill(0,0,width,height,0x75000000);
            String[] labels=OptionMenuChoices.optionMenuLabels(optionMenuKind);
            int rowH=18;
            int menuH=labels.length*rowH;
            drawBookFrame(context,optionMenuX-1,optionMenuY+16,optionMenuW+2,menuH+2,false);
            for(int i=0;i<labels.length;i++){
                int yy=optionMenuY+17+i*rowH;
                boolean currentMaskChoice="source_mask_mode".equals(optionMenuKind)
                        && sourceMask.equals(MaskModeOptions.modeForIndex(i));
                context.fill(optionMenuX,yy,optionMenuX+optionMenuW,yy+rowH-1,
                        currentMaskChoice?EditorPalette.ACTIVE:i%2==0?PANEL_ALT:PANEL);
                if("source_mask_mode".equals(optionMenuKind)) {
                    drawFittedReadableText(context,(currentMaskChoice?"● ":"")+labels[i],
                            optionMenuX+6,yy+5,optionMenuW-12,currentMaskChoice?ACCENT:WHITE,0.9f);
                } else {
                    drawFittedReadableText(context,labels[i],optionMenuX+6,yy+5,
                            optionMenuW-12,WHITE,1.0f);
                }
            }
        }
        if(mouseX>=toolX()+2 && mouseX<toolX()+toolW()-12 && mouseY>=historyTop()+29
                && mouseY<historyTop()+30+historyRows()*14 && maskDialog==null && !manualOpen){
            int row=(mouseY-(historyTop()+30))/14;
            int idx=OPERATIONS.size()-1-operationScroll-row;
            if(row>=0 && row<historyRows() && idx>=0 && idx<OPERATIONS.size()){
                OperationTimeline.Action op=OPERATIONS.get(idx);
                String title=switch(op.abbreviation()){
                    case "КСТ"->"Обычная кисть";case "ГРД"->"Градиентная кисть";
                    case "ПРР"->"Природа";case "ТОН"->"Тон";case "СГЛ"->"Сглаживание";
                    default->"Цветовая коррекция";};
                String label=title+" · "+op.changedBlocks()+" блоков";
                int tooltipW=Math.min(250,textRenderer.getWidth(label)+18);
                int tx=Math.clamp(mouseX+12,4,Math.max(4,width-tooltipW-4));
                int ty=Math.clamp(mouseY+10,4,Math.max(4,height-29));
                context.fill(tx,ty,tx+tooltipW,ty+23,PANEL_ALT);
                context.fill(tx,ty,tx+tooltipW,ty+1,ACCENT);
                drawReadableText(context,textRenderer,label,tx+7,ty+7,WHITE);
            }
        }
        if(maskDialog!=null){
            context.fill(0,0,width,height,0x99000000);
            drawMaskDialog(context);
            if(maskSearch!=null)maskSearch.render(context,mouseX,mouseY,delta);
        }
        if(manualOpen){context.fill(0,0,width,height,0x99000000);drawManual(context);}
        if(natureEnvironmentOpen){context.fill(0,0,width,height,0x99000000);drawEnvironmentDialog(context);}
        // Warnings are on-screen only. Normal brush activity never spams chat.
        if (!anyModalOpen() && TerrainMorphClient.strokeQueueLimitReached()) {
            String warning = "Лимит точек мазка: отпусти ПКМ, чтобы применить накопленное";
            int x=viewport.left()+8, y=viewport.top()+28;
            int labelWidth=Math.min(textRenderer.getWidth(warning)+10,viewport.width()-12);
            context.fill(x-4,y-3,x+labelWidth,y+13,0xC1000000);
            drawReadableText(context,textRenderer,textRenderer.trimToWidth(warning,Math.max(12,labelWidth-8)),x,y,EditorPalette.WARNING);
        }
        String paintNotice=TerrainMorphClient.paintNotice();
        if (paintNotice!=null && !anyModalOpen() && !TerrainMorphClient.strokeQueueLimitReached()) {
            int x=viewport.left()+8, y=viewport.top()+28;
            int labelWidth=Math.min(textRenderer.getWidth(paintNotice)+10,Math.max(20,viewport.width()-12));
            context.fill(x-4,y-3,x+labelWidth,y+13,0xD0000000);
            drawReadableText(context,textRenderer,textRenderer.trimToWidth(paintNotice,Math.max(12,labelWidth-8)),x,y,EditorPalette.WARNING);
        }
        if (EditorRenderMetrics.isEnabled() && !anyModalOpen()) {
            String timings = EditorRenderMetrics.display();
            int x = viewport.left() + 8;
            int y = viewport.bottom() - 18;
            int labelWidth = Math.min(textRenderer.getWidth(timings) + 10, viewport.width() - 12);
            context.fill(x - 4, y - 3, x + labelWidth, y + 13, 0xB7000000);
            drawReadableText(context, textRenderer, timings, x, y, EditorPalette.MUTED);
        }
        if (EditorRenderMetrics.isEnabled() && !anyModalOpen()) {
            String resources = EditorResourceMetrics.display();
            double blitGpu = EditorGpuBlitTimer.lastMilliseconds();
            String info = resources + (blitGpu >= 0 ? String.format(Locale.ROOT, " | GPU blit %.3f мс", blitGpu) : "");
            int x = viewport.left() + 8;
            int y = viewport.bottom() - (EditorWorldViewportTarget.isEnabled() ? 50 : 34);
            int available = Math.max(16, viewport.width() - 12);
            if (textRenderer.getWidth(info) > available) info = textRenderer.trimToWidth(info, available);
            context.fill(x - 4, y - 3, x + Math.min(available,textRenderer.getWidth(info) + 10), y + 13, 0xB7000000);
            drawReadableText(context, textRenderer, info, x, y, EditorPalette.ACCENT);
        }
        EditorRenderMetrics.endGui();
    }
    private String[] correctionSettingLabels() {
        return new String[]{
                "Палитра: "+mode,
                "Цвет текстур: "+(statistic==TextureColorMath.Statistic.MEDIAN?"медиана":"среднее"),
                "Пересчитать текстуры",
                "Керамика: "+(showGlazed?"включена":"выключена"),
                "WASD: "+cameraFlySpeed+" блоков/с",
                "Колесо: "+cameraStep,
                "Модель: "+rampSpace.toUpperCase(Locale.ROOT),
                "Ступеней: "+rampSteps,
                "Фактура: "+textureBias+"%",
                "Автопереход: края",
                "Умный порядок ΔOK",
                "Равные доли: 100%",
                "↶ Палитра (отмена)",
                "Палитра ↷ (повтор)",
                "Взять блок (B)"
        };
    }
    private void applyCorrectionSetting(int index) {
        switch(index) {
            case 0 -> {mode=switch(mode){case "safe"->"natural";case "natural"->"custom";default->"safe";};send("terrainfx palette mode "+mode);}
            case 1 -> statistic=statistic==TextureColorMath.Statistic.MEDIAN?TextureColorMath.Statistic.MEAN:TextureColorMath.Statistic.MEDIAN;
            case 2 -> {helpMatchesCacheKey="";TexturePaletteAnalyzer.scan(MinecraftClient.getInstance(),statistic);}
            case 3 -> showGlazed=!showGlazed;
            case 4 -> {cameraFlySpeed=cameraFlySpeed>=120?12:Math.min(120,cameraFlySpeed+12);savePreferences();}
            case 5 -> cameraStep=cameraStep==20?1:Math.min(20,cameraStep+1);
            case 6 -> rampSpace=rampSpace.equals("oklab")?"oklch":"oklab";
            case 7 -> rampSteps=switch(rampSteps){case 4->6;case 6->8;case 8->12;default->4;};
            case 8 -> textureBias=textureBias>=60?0:textureBias+15;
            case 9 -> autoPaletteRamp();
            case 10 -> smartSortPalette();
            case 11 -> equalPaletteWeights();
            case 12 -> undoPalette();
            case 13 -> redoPalette();
            case 14 -> sampleWorldBlock();
            default -> {return;}
        }
        savePreferences();
        refreshLayout();
    }

    private void drawManual(DrawContext context) {
        int mw=Math.min(540,width-32),mh=Math.min(360,height-28);
        int mx=(width-mw)/2,my=(height-mh)/2;
        context.fill(mx-2,my-2,mx+mw+2,my+mh+2,EditorPalette.BORDER);
        context.fill(mx,my,mx+mw,my+mh,EditorPalette.PANEL);
        drawReadableText(context, textRenderer,Text.literal("TerraIDE 0.7.73 • Руководство и клавиши"),mx+12,my+13,WHITE);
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
            case 0 -> "G — закрыть редактор. I — инверсия управления. B — взять кубический блок под курсором. Alt+H — справка; Alt+N — Природа; Alt+P — пресеты; Alt+C — настройки цвета; Alt+T — режим импорта; Alt+R — новый узор природы. Alt+B — взять палитру участка; Alt+V — HSV-подбор; Alt+O — подсветка на рельефе; Alt+J — до/после; Alt+Q — равные доли; Alt+L — анализ. Ctrl+Z / Ctrl+Y — перемещение по истории мазков. Ctrl+Alt+Z / Ctrl+Alt+Y — история палитры. ПКМ по миру — рисование. ЛКМ в мире — поворот камеры. Shift при наведении — развёрнутая справка. Колёсико над списком — прокрутка, над миром в полёте — движение к цели.";
            case 1 -> "Axiom используется для формы земли и гор, TerrainMorph — только для замены существующих блоков. Во вкладке ПРИРОДА каждая кисть имеет собственные параметры. Страница Кисть содержит общие дальность, радиус и силу; Характер, Фактура и Зона меняют художественные правила текущего инструмента. Лесная почва теперь отдаёт приоритет подзолу и земле, а мох кладёт небольшими пятнами во влажных местах.";
            case 2 -> "Справа две вкладки: HSV-подбор и маска по блокам. Градиент: перетаскивай иконки блоков для изменения порядка. Ctrl+клик выделяет несколько ступеней; Delete удаляет выделенные. Импорт по умолчанию добавляет новые блоки. Режимы импорта: добавить, заменить, смешать доли, добавить с сортировкой. По светлоте, Порядок ΔOK и OKLab/OKLCH помогают уменьшать визуальные скачки. Только полноценные кубические блоки. Ctrl+Alt+Z отменяет редактирование палитры независимо от мира.";
            case 4 -> "Защита: «Влиять на другие блоки» включает обычные обновления соседей. Без галочки TerraIDE записывает состояние напрямую, не проверяя опору соседних блоков. Игровые тики и физика сущностей продолжают работать.";
            case 3 -> "Цветовой 3D-слой над рельефом включается сочетанием Alt+O. Он показывает примерную замену, но не полноценные текстуры блоков. Alt+O переключает цвет/маску/выкл, Alt+J временно показывает оригинал для сравнения. Серверный /terrainfx preview3d рассчитывает свою, авторитетную оценку без изменения мира. Тёмная непрозрачная тема обеспечивает читаемость на любом фоне. Левая панель содержит инструменты и общие настройки и параметры инструмента одной прокручиваемой колонкой, правая — HSV-подбор с градиентом и маску по блокам. У обычной кисти выбирается конкретный блок; у градиентной — собственная палитра. Остальные инструменты подбирают материалы автоматически. В списке действует колёсико мыши. Shift над кнопкой открывает расширенную подсказку. Большой монитор 2560×1440 не гарантирует одинаковое число GUI-пикселей: масштаб Minecraft настраивается отдельно.";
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
        } else if(manualPage==2) {
            int x=mx+17,y=my+88,w=mw-34;
            drawReadableText(context,textRenderer,"Градиент — максимальное число блоков",x,my+73,WHITE);
            context.fill(x,y,x+w,y+36,EditorPalette.RAISED);
            drawFittedReadableText(context,"Лимит блоков: " + gradientLimit + "   ▾",x+12,y+12,w-24,ACCENT,1.0f);
            context.drawWrappedText(textRenderer,EditorFont.body(
                    "Нажми на лимит для переключения: 24 → 32 → 48 → 64 → 96. " +
                    "Настройка сохраняется и применяется к импорту и добавлению блоков."),
                    x,my+137,w,MUTED,false);
            context.drawWrappedText(textRenderer,EditorFont.body(
                    "В градиенте сейчас: " + gradientStops.size() + " блоков. " +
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
            if (affectOtherBlocks) drawReadableText(context,textRenderer,"✓",x+12,y+11,ACCENT);
            drawFittedReadableText(context,"Влиять на другие блоки",x+32,y+11,w-42,WHITE,1.0f);
            String explanation = affectOtherBlocks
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
            if(fastChunkWrites)drawReadableText(context,textRenderer,"✓",x+12,fastY+11,ACCENT);
            drawFittedReadableText(context,"Быстрая запись в чанки (эксперимент)",x+32,fastY+11,w-42,WHITE,0.92f);
            context.drawWrappedText(textRenderer,EditorFont.body(
                    "По умолчанию выключена. Работает только у обычной кисти, без обновления соседей, " +
                    "для проверенных каменных и почвенных блоков. Остальное — обычная запись. " +
                    "Испытывай на копии мира; состояние фиксируется при начале мазка."),
                    mx+20,my+230,mw-40,MUTED,false);
        } else if(manualPage==6) {
            String[] controls=correctionSettingLabels();
            int colWidth=(mw-36)/2;
            for(int i=0;i<controls.length;i++) {
                int col=i/8,row=i%8;
                int x=mx+13+col*(colWidth+8), y=my+73+row*29;
                context.fill(x,y,x+colWidth,y+25,i%2==0?EditorPalette.PANEL_ALT:EditorPalette.RAISED);
                context.fill(x,y,x+colWidth,y+1,BOOK_GOLD);
                drawFittedReadableText(context,controls[i],x+6,y+8,colWidth-12,WHITE,1.0f);
            }
            drawScaledReadableText(context,"Настройки цвета, палитры, скорости камеры и градиента",mx+15,my+mh-31,MUTED,0.8f);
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
                context.drawWrappedText(textRenderer,EditorFont.body(item.help+"  Настройки расположены в единой панели под общими параметрами, а для природных кистей: общие настройки, характеристики, фактура и зона без переключения вкладок. Shift над инструментом показывает подробную теорию."),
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
    
    
    private void drawReadableText(DrawContext context, net.minecraft.client.font.TextRenderer font,
                                  Text text, int x, int y, int color) {
        context.drawText(font,EditorFont.body(text),x,y,color,false);
    }
    private void drawReadableText(DrawContext context, net.minecraft.client.font.TextRenderer font,
                                  String text, int x, int y, int color) {
        context.drawText(font,EditorFont.body(text),x,y,color,false);
    }
    private void drawScaledReadableText(DrawContext context,String text,int x,int y,int color,float scale){
        // Density is controlled by layout spacing and clipping, not subpixel
        // scaling of individual glyphs. Fractional scales blur thin Cyrillic.
        context.drawText(textRenderer,EditorFont.body(text),x,y,color,false);
    }
    private void drawFittedReadableText(DrawContext context,String text,int x,int y,int maxWidth,int color,float maxScale){
        int w=Math.max(8,maxWidth);
        int natural=textRenderer.getWidth(EditorFont.body(text));
        if(natural<=w){
            drawReadableText(context,textRenderer,text,x,y,color);
            return;
        }
        float scaleX=w/(float)Math.max(1,natural);
        if(scaleX>=0.73f){
            // Compression is horizontal only: keep Minecraft's sharp nine-pixel glyph height.
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(x,y);
            context.getMatrices().scale(scaleX,1.0f);
            context.drawText(textRenderer,EditorFont.body(text),0,0,color,false);
            context.getMatrices().popMatrix();
            return;
        }
        int ellipsis=textRenderer.getWidth(EditorFont.body("…"));
        String visible=textRenderer.trimToWidth(text,Math.max(1,w-ellipsis))+"…";
        drawReadableText(context,textRenderer,visible,x,y,color);
    }

    private void drawToolListHeading(DrawContext context,String title,int x,int y,int availableWidth) {
        int textWidth=textRenderer.getWidth(EditorFont.body(title));
        if(textWidth<=availableWidth) {
            drawReadableText(context,textRenderer,title,x,y,WHITE);
            return;
        }
        // Only compress this heading horizontally when the GUI font requires it.
        // Its height remains the native pixel-aligned Minecraft font height.
        float scaleX=availableWidth/(float)Math.max(1,textWidth);
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x,y);
        context.getMatrices().scale(scaleX,1.0f);
        context.drawText(textRenderer,EditorFont.body(title),0,0,WHITE,false);
        context.getMatrices().popMatrix();
    }

    /** Wrap notes by actual font pixel width, never painting beyond the tool panel. */
    private int drawWrappedPanelText(DrawContext context,String content,int x,int y,
                                     int availableWidth,int bottom,int color) {
        StringBuilder line=new StringBuilder();
        for(String word:content.strip().split("\\s+")) {
            if(word.isEmpty())continue;
            String candidate=line.isEmpty()?word:line+" "+word;
            if(!line.isEmpty()&&textRenderer.getWidth(EditorFont.body(candidate))>availableWidth) {
                if(y+9>bottom)return y;
                drawFittedReadableText(context,line.toString(),x,y,availableWidth,color,1.0f);
                y+=12;
                line.setLength(0);
            }
            if(!line.isEmpty())line.append(' ');
            line.append(word);
        }
        if(!line.isEmpty()&&y+9<=bottom) {
            drawFittedReadableText(context,line.toString(),x,y,availableWidth,color,1.0f);
            y+=12;
        }
        return y;
    }

    private void drawCompactLabels(DrawContext context) {
        EditorChromeRenderer.drawCompactLabels(context, textRenderer, compactLabels,
                width, height, rx(), pw(), CHROME_THEME);
    }
    private void drawTabGlyphs(DrawContext context) {
        EditorChromeRenderer.drawTabGlyphs(context, tabGlyphs, rightPanel,
                CHROME_THEME);
    }
    private void drawToolGlyphs(DrawContext context) {
        EditorChromeRenderer.drawToolGlyphs(context, toolGlyphs, tool,
                sourceMask, targetMask, CHROME_THEME);
    }
    private void drawVerticalTools(DrawContext context) {
        EditorChromeRenderer.drawVerticalTools(context, textRenderer, ALL_TOOL_GROUPS,
                ALL_TOOL_TITLES, listX(), listW(), height, toolListScroll,
                TOOL_GROUP_HEADER, TOOL_ICON_COLUMNS, TOOL_ICON_STEP, CHROME_THEME);
    }
    private void drawCategoryIcons(DrawContext context) { }
    private int toolIndex() {
        Tool[] items=tools();
        for(int i=0;i<items.length;i++) if(items[i].id.equals(tool)) return i;
        return -1;
    }
}
