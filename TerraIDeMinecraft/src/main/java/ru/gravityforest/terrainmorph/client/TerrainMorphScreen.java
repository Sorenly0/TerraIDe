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
    static final EditorSettings SETTINGS = new EditorSettings();
    private final EditorInputController inputController=new EditorInputController(this);
    private final EditorWidgetBuilder widgetBuilder=new EditorWidgetBuilder(this);
    private final EditorGradientController gradientController=new EditorGradientController(this);
    private final EditorPickerController pickerController=new EditorPickerController(this);
    private final EditorHsvController hsvController=new EditorHsvController(this);
    private final EditorScreenRenderer screenRenderer=new EditorScreenRenderer(this);
    MinecraftClient mc(){return client;}
    net.minecraft.client.font.TextRenderer font(){return textRenderer;}
    <T extends net.minecraft.client.gui.Element & net.minecraft.client.gui.Drawable & net.minecraft.client.gui.Selectable> T addEditorWidget(T widget){return addDrawableChild(widget);}
    boolean baseMouseClicked(Click click,boolean doubled){return super.mouseClicked(click,doubled);}
    boolean baseMouseScrolled(double x,double y,double horizontal,double vertical){return super.mouseScrolled(x,y,horizontal,vertical);}
    void baseMouseMoved(double x,double y){super.mouseMoved(x,y);}
    boolean baseMouseDragged(Click click,double dx,double dy){return super.mouseDragged(click,dx,dy);}
    boolean baseMouseReleased(Click click){return super.mouseReleased(click);}
    boolean baseKeyPressed(KeyInput input){return super.keyPressed(input);}
    void baseRender(DrawContext context,int x,int y,float delta){super.render(context,x,y,delta);}

    public static void loadPreferences(){SETTINGS.loadPreferences();}
    public static void savePreferences(){SETTINGS.savePreferences();}
    public static void sync(MinecraftClient client){SETTINGS.sync(client);}

    final BlockPickerState picker=new BlockPickerState();
    boolean hsvEyedropperActive;
    TextFieldWidget maskSearch;
    final EditorDerivedState derivedState=new EditorDerivedState();
    final ru.gravityforest.terrainmorph.core.GradientPreviewRaster gradientRaster=new ru.gravityforest.terrainmorph.core.GradientPreviewRaster();
    Set<String> selectedMaskCache=Set.of();
    List<String> selectedMaskSorted=List.of();
    long selectedMaskRevision=-1;
    int maskSelectedScroll;
    
    static final OperationTimeline OPERATIONS = EditorOperationFeedback.operations();
    static final java.util.ArrayDeque<String> RECENT_BLOCKS = EditorOperationFeedback.recentBlocks();
    public static void biomeRequested() { EditorOperationFeedback.biomeRequested(); }
    // UI-only caches: no OpenGL textures, automatically bounded to the current screen.
    int hsvCachedHue = -1;
    int hsvCachedSize = -1;
    int[] hsvColumnColors = new int[0];
    int[] hueBarColors = new int[0];
    final java.util.Map<String, ItemStack> itemIconCache = new java.util.LinkedHashMap<>(128, .75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, ItemStack> eldest) {
            return size() > 128;
        }
    };

    ItemStack itemIcon(String id) {
        ItemStack cached = itemIconCache.get(id);
        if (cached != null) return cached;
        Identifier identifier = Identifier.tryParse(id);
        if (identifier == null || !Registries.BLOCK.containsId(identifier)) return ItemStack.EMPTY;
        ItemStack created = new ItemStack(Registries.BLOCK.get(identifier).asItem());
        itemIconCache.put(id, created);
        return created;
    }

    final EditorPreviewCache previewCache=new EditorPreviewCache();
    PerceptualPalette.Audit auditPalette(){return previewCache.auditPalette(SETTINGS,this::paletteSamples);}
    int[] patchColors(int columns,int rows){return previewCache.patchColors(SETTINGS,derivedState.normalized(SETTINGS.gradientStops,SETTINGS.gradientWeights),columns,rows,this::actualColor);}
    int[] recommendedPreviewColors(int columns,int rows){return previewCache.recommendedPreviewColors(SETTINGS,helpMatches,columns,rows,this::actualColor);}
    int[] idealPreview(int start,int end,int width){return previewCache.idealPreview(SETTINGS,start,end,width);}
    int operationScroll = 0;
    static final int OPERATION_ROWS = 5;
    public static void resetSessionHistory() { OPERATIONS.clear(); }
    static void rememberPaintBlock(String id) { EditorOperationFeedback.rememberPaintBlock(id); }
    public static boolean captureOperationFeedback(String raw) { return EditorOperationFeedback.capture(raw); }

    boolean natureEnvironmentOpen = false;

    boolean manualOpen = false;
    int manualPage = 0;
    int manualCategoryIndex = 0;
    int manualToolIndex = -1;
    String rebindAction = null;
    String rebindMessage = "Нажми на строку, чтобы изменить сочетание Alt + буква.";

    final List<TabGlyph> tabGlyphs = new ArrayList<>();

    static final String[] BIOME_IDS = {
            "minecraft:plains", "minecraft:sunflower_plains", "minecraft:forest", "minecraft:flower_forest",
            "minecraft:birch_forest", "minecraft:dark_forest", "minecraft:taiga", "minecraft:snowy_taiga",
            "minecraft:swamp", "minecraft:savanna", "minecraft:desert", "minecraft:jungle",
            "minecraft:sparse_jungle", "minecraft:meadow", "minecraft:cherry_grove", "minecraft:badlands",
            "minecraft:stony_peaks", "minecraft:snowy_slopes", "minecraft:river", "minecraft:beach",
            "minecraft:frozen_river", "minecraft:ocean"
    };

    int helpDrag=-1, selectedPreset=0;
    int helpScroll=0;
    static final int HELP_RECOMMENDATIONS=8;
    static final int HELP_ROW=HsvPanelLayout.MATCH_ROW;
    TextFieldWidget presetName;
    String presetMessage="";
    java.util.List<String> presetNames=java.util.List.of();
    final java.util.List<HelpTip> helpTips=new java.util.ArrayList<>();
    record RecentBlockWidget(ButtonWidget widget,String id) { }
    final List<RecentBlockWidget> recentBlockWidgets=new ArrayList<>();
    final List<CompactLabel> compactLabels = new ArrayList<>();
    final List<ToolGlyph> toolGlyphs = new ArrayList<>();
    record HelpTip(int x,int y,int w,int h,String description) { }
    final GradientCandidateCache gradientCandidateCache = new GradientCandidateCache();
    java.util.List<GradientHelp.Match> helpMatches=java.util.List.of();
    void invalidateHelpMatches(){hsvController.invalidate();}
    void refreshHelpMatches(){hsvController.refreshMatches();}
    // Exact eligible source captured by the HSV eyedropper. It stays pinned only
    // while the same color endpoint is active and its sampled RGB is unchanged.
    String sampledHsvBlockId="";
    int sampledHsvRgb=-1, sampledHsvStage=-1;

    String paletteNotice = "";
    final GradientPaletteHistory paletteHistory = new GradientPaletteHistory(32);

    TextFieldWidget rightSearch;
    List<String> blockResults = List.of();
    int rightPage, stopScroll, activeStop=-1;
    final Set<String> multiSelectedStops = new HashSet<>();
    int stopReorderFrom = -1, stopReorderTo = -1;
    int weightDrag = -1;
    boolean softnessDrag;
    boolean stopScrollbarDrag;
    int stopTrackY, stopTrackH;
    int visibleStopRows() {return Math.clamp((height-330)/31,2,Math.min(8,Math.max(2,SETTINGS.gradientStops.size())));}
    static final int STOP_ROW = 31;
    int resultRows, gradientTop;
    static final int ITEM_ROW = 20;

    int palettePage, listScroll;
    TextFieldWidget search;
    List<String> paletteEntries = List.of();
    int sliderDrag = -1;
    double lastWorldX = -1, lastWorldY = -1;
    final EditorCameraController cameraController=new EditorCameraController();
    long lastReachSync;
    static final String[] CATEGORY_LABELS = {"◐", "✿", "▦", "≈", "♣", "♧", "▧"};
    static final int ACCENT = EditorPalette.ACCENT;
    static final int BOOK_GOLD = EditorPalette.BORDER;
    static final int BOOK_PARCHMENT = EditorPalette.RAISED;
    static final int BOOK_SHADOW = EditorPalette.SHADOW;
    static final Map<String, Identifier> TOOL_ICONS = createToolIcons();
    static final Identifier MASK_SOURCE_ICON = Identifier.of("terrainmorph", "textures/gui/tools/mask_source.png");
    static final Identifier MASK_TARGET_ICON = Identifier.of("terrainmorph", "textures/gui/tools/mask_target.png");
    static final int PANEL = EditorPalette.PANEL;
    static final int PANEL_ALT = EditorPalette.PANEL_ALT;
    static final int WHITE = EditorPalette.TEXT, MUTED = EditorPalette.MUTED;
    static final int BORDER = EditorPalette.BORDER;
    static final EditorChromeRenderer.Theme CHROME_THEME =
            new EditorChromeRenderer.Theme(PANEL_ALT, BOOK_GOLD, BOOK_PARCHMENT,
                    BOOK_SHADOW, WHITE, ACCENT, BORDER);

    static Map<String, Identifier> createToolIcons() {
        java.util.HashMap<String, Identifier> icons = new java.util.HashMap<>();
        for (Tool[] list : new Tool[][] {BRUSHES, TONAL, COLOUR, MORPHOLOGY, SMOOTHING, NATURE}) {
            for (Tool item : list) {
                icons.put(item.id, Identifier.of("terrainmorph", "textures/gui/tools/" + item.id + ".png"));
            }
        }
        return java.util.Map.copyOf(icons);
    }

    public TerrainMorphScreen() { super(Text.literal("TerraIDE 0.7.81")); }
    public static String toolName() {
        for (Tool t : tools()) if (t.id.equals(SETTINGS.tool)) return t.title;
        return SETTINGS.tool;
    }
    public static int radius() { return SETTINGS.radius; }
    public static String brushShape() { return SETTINGS.brushShape; }
    public static int brushHeight() { return SETTINGS.brushHeight; }
    public static int reach() { return SETTINGS.reach; }
    public static boolean biomeMode() { return SETTINGS.tool.equals("biome_brush"); }
    public static String biome() { return SETTINGS.biome; }
    public static String mask() { return SETTINGS.sourceMask; }
    public static int previewMinimumY() { return SETTINGS.heightMaskEnabled ? SETTINGS.natureMinY : Integer.MIN_VALUE; }
    public static int previewMaximumY() { return SETTINGS.heightMaskEnabled ? SETTINGS.natureMaxY : Integer.MAX_VALUE; }
    public static boolean previewHeightAllowed(int y) {
        return ru.gravityforest.terrainmorph.core.HeightRangeMask.allows(
                SETTINGS.heightMaskEnabled, SETTINGS.natureMinY, SETTINGS.natureMaxY, y);
    }
    public static boolean acceptsPreviewBlock(String id) { return true; }
    public static boolean isGradientBrush() { return SETTINGS.tool.equals("gradient_brush") && !biomeMode(); }
    public static boolean gradientHasTarget(String sourceId) {
        for (int i=0;i<SETTINGS.gradientStops.size() && i<SETTINGS.gradientWeights.size();i++) {
            if (SETTINGS.gradientWeights.get(i)>0 && previewTargetAllowed(sourceId,SETTINGS.gradientStops.get(i))) return true;
        }
        return false;
    }
    
    public static String previewKey() {
        return SETTINGS.tool + ":" + SETTINGS.biome + ":" + SETTINGS.radius + ":" + SETTINGS.brushShape + ":" + SETTINGS.brushHeight + ":" + SETTINGS.slope + ":" + SETTINGS.strength + ":" + SETTINGS.sourceMask + ":" + SETTINGS.targetMask
                + ":" + SETTINGS.sourceBlocks.hashCode() + ":" + SETTINGS.targetBlocks.hashCode() + ":" + SETTINGS.natureAngle + ":" + SETTINGS.natureMoisture + ":" + SETTINGS.naturePatch + ":" + SETTINGS.natureDetail
                + ":" + SETTINGS.heightMaskEnabled + ":" + SETTINGS.natureMinY + ":" + SETTINGS.natureMaxY + ":" + SETTINGS.natureSeed + ":" + SETTINGS.natureFeather
                + ":" + SETTINGS.natureEnvironment + ":" + SETTINGS.natureGeology
                + ":" + SETTINGS.natureStrataThickness + ":" + SETTINGS.natureStrataTilt + ":" + SETTINGS.natureGrassMode + ":" + SETTINGS.gradientStops
                + ":" + SETTINGS.gradientWeights + ":" + SETTINGS.worldPreviewMode + ":" + SETTINGS.compareBefore;
    }
    public static boolean previewEnabled() { return !SETTINGS.worldPreviewMode.equals("off") && !SETTINGS.compareBefore; }
    public static boolean previewCoverage() { return SETTINGS.worldPreviewMode.equals("coverage"); }
    public static String previewTool() { return SETTINGS.tool; }
    public static String previewPaintBlockId() { return SETTINGS.paintBlock; }
    public static int previewRelief() { return SETTINGS.slope; }
    public static int previewPatch() { return SETTINGS.naturePatch; }
    public static int previewSeed() { return SETTINGS.natureSeed; }
    public static java.util.List<String> previewGradientStops() { return java.util.List.copyOf(SETTINGS.gradientStops); }
    public static java.util.List<Integer> previewGradientWeights() { return java.util.List.copyOf(SETTINGS.gradientWeights); }
    public static boolean previewSourceAllowed(String id) {
        return SourceBlockMask.allows(SETTINGS.sourceMask,SETTINGS.sourceBlocks,id);
    }
    public static boolean previewTargetAllowed(String oldId, String newId) {
        return ToolMaterialPolicy.allows(SETTINGS.tool,SETTINGS.targetMask,SETTINGS.targetBlocks,oldId,newId);
    }
    public static String previewEnvironment() { return SETTINGS.natureEnvironment; }
    public static String previewGeology() { return SETTINGS.natureGeology; }
    public static NatureBrush.Options previewNatureOptions() {
        return new NatureBrush.Options(SETTINGS.natureAngle,SETTINGS.natureMoisture,SETTINGS.naturePatch,SETTINGS.natureDetail,SETTINGS.strength,
                previewMinimumY(),previewMaximumY(),SETTINGS.natureSeed,SETTINGS.natureFeather,
                SETTINGS.natureStrataThickness,SETTINGS.natureStrataTilt,SETTINGS.natureGrassMode);
    }
    public static int slope() { return SETTINGS.slope; }

    static Tool[] tools() { return ToolCatalog.forCategory(SETTINGS.category); }

    void rememberPalette() {gradientController.rememberPalette();}
    void undoPalette() {gradientController.undoPalette();}
    void redoPalette() {gradientController.redoPalette();}
    int actualColor(String id) {return gradientController.actualColor(id);}
    PerceptualPalette.Sample sample(String id) {return gradientController.sample(id);}
    List<PerceptualPalette.Sample> paletteSamples() {return gradientController.paletteSamples();}
    void smartSortPalette() {gradientController.smartSortPalette();}
    void equalPaletteWeights() {gradientController.equalPaletteWeights();}
    void autoPaletteRamp() {gradientController.autoPaletteRamp();}
    void sampleWorldBlock() {gradientController.sampleWorldBlock();}
    void updateGradient() {gradientController.updateGradient();}
    void normalizeWeights() {gradientController.normalizeWeights();}
    void addGradientStop(String id) {gradientController.addGradientStop(id);}
    void removeSelectedGradientStops() {gradientController.removeSelectedGradientStops();}
    void removeGradientStop(int index) {gradientController.removeGradientStop(index);}
    void moveGradientStop(int i,int delta) {gradientController.moveGradientStop(i,delta);}
    void changeWeight(int index,double x) {gradientController.changeWeight(index,x);}
    void reverseGradient() {gradientController.reverseGradient();}
    void clearGradient() {gradientController.clearGradient();}
    void changeGradientCategoryAutomatically(String blockId) {gradientController.changeGradientCategoryAutomatically(blockId);}
    void sortGradient() {gradientController.sortGradient();}
    ButtonWidget btn(String title, String help, int x, int y, int w, int h, Runnable onClick) {
        return coloredButton(title, help, x, y, w, h, false, onClick);
    }
    ButtonWidget coloredButton(String title, String help, int x, int y, int w, int h,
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

    boolean gradientEnabled(String id) {
        int index=SETTINGS.gradientStops.indexOf(id);
        return index>=0 && index<SETTINGS.gradientWeights.size() && SETTINGS.gradientWeights.get(index)>0
                && previewTargetAllowed(id,id);
    }
    List<Integer> visibleStops() {
        return derivedState.visible(SETTINGS.gradientStops,SETTINGS.gradientCategory,SETTINGS.showOtherCategories);
    }
    int activeStopCount() {
        int count=0;for(String id:SETTINGS.gradientStops) if(gradientEnabled(id)) count++;
        return count;
    }
    int maxStopScroll() {return Math.max(0,visibleStops().size()-visibleStopRows());}
    int stopListY() {return gradientTop+15;}
    void updateStopScroll(double y) {
        int max = maxStopScroll();
        if (max == 0) {stopScroll=0;return;}
        int thumb = Math.max(15,(int)Math.round(stopTrackH*(visibleStopRows()/(double)Math.max(1,visibleStops().size()))));
        double fraction=Math.clamp((y-stopTrackY-thumb/2.0)/Math.max(1,stopTrackH-thumb),0.0,1.0);
        int next=(int)Math.round(fraction*max);
        if (next!=stopScroll) {stopScroll=next;refreshLayout();}
    }
    void refresh() { savePreferences(); clearAndInit(); }
    
    void refreshLayout() { clearAndInit(); }
    void selectTool(Tool t) {
        if (NatureBrush.isNatureTool(SETTINGS.tool)) SETTINGS.rememberCurrentNatureProfile();
        SETTINGS.tool = t.id;
        if (NatureBrush.isNatureTool(SETTINGS.tool)) {
            SETTINGS.applyStoredNatureProfile(SETTINGS.tool);
            applyNatureDefaults();
            SETTINGS.syncNatureProfile();
        }
        SETTINGS.send("terrainfx studio " + SETTINGS.tool);
        SETTINGS.send("terrainfx falling-foundation " + (SETTINGS.fallingFoundationTools.contains(SETTINGS.tool)?"on":"off"));
        SETTINGS.syncInternalInfluence();
        refresh();
    }
    void applyNatureDefaults() {

    }

    void applyNatureQuickPreset(int selectedIndex) {
        if (!NatureBrush.isNatureTool(SETTINGS.tool)) return;
        int[] profile = NatureSettingsProfile.applyQuickPreset(selectedIndex, SETTINGS.currentNatureProfile());
        SETTINGS.natureAngle=profile[0];SETTINGS.natureMoisture=profile[1];SETTINGS.naturePatch=profile[2];SETTINGS.natureDetail=profile[3];
        SETTINGS.natureSeed=profile[6];SETTINGS.natureFeather=profile[7];
        SETTINGS.natureStrataThickness=profile[8];SETTINGS.natureStrataTilt=profile[9];
        SETTINGS.rememberCurrentNatureProfile();

        SETTINGS.syncNatureProfile();
    }

    int pw() { return EditorLayout.rightWidth(width); }
    int rx() { return EditorLayout.rightX(width); }
    int gradientPopupWidth(){return Math.min(254,Math.max(178,width/4));}
    int gradientPopupX(){return (width-gradientPopupWidth())/2;}
    boolean insideGradientPopup(double mx,double my){
        return mx>=gradientPopupX()-4 && mx<gradientPopupX()+gradientPopupWidth()+4 && my>=5 && my<height-4;
    }
    int rail() { return EditorLayout.railWidth(width); }
    int listX() { return rail() + 3; }
    int listW() { return EditorLayout.toolListWidth(width); }
    int toolX() { return listX() + listW() + 5; }
    int toolW() { return EditorLayout.toolWidth(width); }
    int rightBottom() { return EditorLayout.rightBottom(height); }
    static final Tool[][] ALL_TOOL_GROUPS=ToolCatalog.ALL_TOOL_GROUPS;
    static final String[] ALL_TOOL_TITLES={"КИСТИ","ТОН","ЦВЕТ","МОРФОЛОГИЯ","СГЛАЖИВАНИЕ","ПРИРОДА"};
    
    static final int TOOL_ICON_SIZE = 18, TOOL_ICON_STEP = 19, TOOL_GROUP_HEADER = 16;
    static final int TOOL_ICON_COLUMNS = 3;
    int listContentHeight() {
        int total=0;
        for(Tool[] group:ALL_TOOL_GROUPS)total+=TOOL_GROUP_HEADER + ((group.length+TOOL_ICON_COLUMNS-1)/TOOL_ICON_COLUMNS)*TOOL_ICON_STEP + 7;
        return total+9;
    }
    int maxToolScroll() {return Math.max(0,listContentHeight()-(height-44));}
    int toolListScroll=0, settingsScroll=0;
    boolean toolScrollbarDrag=false, settingsScrollbarDrag=false;
    boolean recentScrollbarDrag=false;
    static int recentPage=0;
    String optionMenuKind=null;
    boolean gradientEditorOpen=false;
    boolean weightDragInline;
    int gradientListScroll;
    boolean gradientAdvancedOpen;
    boolean gradientHistoryExpanded;
    static final int GRADIENT_INLINE_ROW = GradientPanelLayout.ROW_HEIGHT;
    boolean gradientTool() { return SETTINGS.tool.equals("gradient_brush") && !biomeMode(); }
    // A dedicated viewport avoids pushing the palette below the history on compact screens.
    int gradientPanelY() { return actionsY()+35; }
    int gradientRowsY() { return gradientPanelY()+49; }
    int gradientInnerX() { return toolX()+5; }
    int gradientInnerWidth() { return toolW()-14; }
    int gradientRowsBottom() { return toolSectionBottom()-5; }
    int gradientVisibleRows() {
        return GradientPanelLayout.visibleRows(gradientRowsY(),gradientRowsBottom(),GRADIENT_INLINE_ROW);
    }
    int gradientEntryCount() { return gradientAdvancedOpen?10:SETTINGS.gradientStops.size(); }
    int maxGradientListScroll() {
        return GradientPanelLayout.maxScroll(gradientEntryCount(),gradientVisibleRows());
    }
    void clampGradientListScroll() {
        gradientListScroll=Math.clamp(gradientListScroll,0,maxGradientListScroll());
    }
    boolean overGradientList(double x,double y) {
        return gradientTool() && x>=toolX() && x<toolX()+toolW()
                && y>=gradientRowsY() && y<gradientRowsBottom();
    }
    int historyRows() {
        return Math.clamp((height-historyTop()-36)/14,3,11);
    }
    int historyTop() {
        int preferred=EditorPanelSizing.historyHeight(height,gradientTool(),gradientHistoryExpanded);
        int minimumTop=gradientTool() ? gradientRowsY()+GRADIENT_INLINE_ROW+12
                : parameterTop()+commonSliderCount()*SLIDER_ROW+35;
        return Math.min(height-65,Math.max(minimumTop,height-preferred));
    }
    int gradientListRowY(int index) {return gradientRowsY()+(index-gradientListScroll)*GRADIENT_INLINE_ROW;}

    final Set<ButtonWidget> gradientModalButtons = new java.util.LinkedHashSet<>();
    boolean buildingGradientModalButtons;
    boolean anyModalOpen() {
        return picker.mode != null || manualOpen || natureEnvironmentOpen
                || optionMenuKind != null || gradientEditorOpen;
    }
    void lockBackgroundWidgets() {
        boolean modal = anyModalOpen();
        if (!modal) return;
        sliderDrag=-1;
        helpDrag=-1;
        toolScrollbarDrag=false;
        settingsScrollbarDrag=false;
        recentScrollbarDrag=false;
        ScreenModalGuard.lock(children(), picker.mode != null,
                optionMenuKind != null || manualOpen || natureEnvironmentOpen,
                gradientEditorOpen, maskSearch, presetName, gradientModalButtons);
    }
    int optionMenuX, optionMenuY, optionMenuW;
    record ToolListWidget(ButtonWidget widget,Tool item) { }
    final List<ToolListWidget> visibleToolList=new ArrayList<>();
    void addAllToolButtons() {widgetBuilder.addAllToolButtons();}
    void addMaskRailButton(String side,int x,int y,Identifier texture,String title,String description) {widgetBuilder.addMaskRailButton(side,x,y,texture,title,description);}
    void selectFromList(String label,Tool item) {
        SETTINGS.rememberToolMaterials();
        if(NatureBrush.isNatureTool(SETTINGS.tool))SETTINGS.rememberCurrentNatureProfile();
        SETTINGS.category=label;
        settingsScroll=0;
        if(NatureBrush.isNatureTool(item.id)){
            SETTINGS.tool=item.id;SETTINGS.applyStoredNatureProfile(SETTINGS.tool);applyNatureDefaults();SETTINGS.syncNatureProfile();
        } else SETTINGS.tool=item.id;
        SETTINGS.activateToolMaterials();
        if(!biomeMode()){
            SETTINGS.syncToolMaterials();
            SETTINGS.send("terrainfx studio "+SETTINGS.tool);
            SETTINGS.send("terrainfx falling-foundation "+(SETTINGS.fallingFoundationTools.contains(SETTINGS.tool)?"on":"off"));
            SETTINGS.syncInternalInfluence();
        }
        refresh();
    }
    int commonSliderCount() {
        return EditorToolLayout.commonSliderCount(SETTINGS.tool,SETTINGS.category,SETTINGS.brushShape);
    }

    String brushShapeLabel(){return switch(SETTINGS.brushShape){
        case "oval"->"Овал";case "square"->"Квадрат";
        case "rectangle"->"Прямоугольник";case "diamond"->"Ромб";
        default->"Круг";
    };}
    int toolSectionTop() {return parameterTop()+commonSliderCount()*SLIDER_ROW+6;}
    int toolSectionBottom() {return historyTop()-9;}
    int sliderY(int row) {
        return parameterTop()+row*SLIDER_ROW+(row>=commonSliderCount()?6:0);
    }
    int settingsContentHeight() {return activeSliders().length*SLIDER_ROW+67;}
    int maxSettingsScroll() {
        // Parameter controls should stay fully visible and use the free vertical
        // space in the left panel instead of creating a second tiny scrollbar.
        return 0;
    }
    int settingsScrollbarTop() {return toolSectionTop()+9;}
    int settingsScrollbarHeight() {return Math.max(12,toolSectionBottom()-settingsScrollbarTop());}
    int listScrollbarTop() {return 35;}
    int listScrollbarHeight() {return Math.max(24,height-47);}
    void updateSettingsScroll(double mouseY) {
        int max=maxSettingsScroll();
        if(max==0){settingsScroll=0;return;}
        int track=settingsScrollbarHeight(),visible=Math.max(1,toolSectionBottom()-toolSectionTop());
        int thumb=Math.max(12,Math.min(track,(int)Math.round(track*visible/(double)(visible+max))));
        double factor=Math.clamp((mouseY-settingsScrollbarTop()-thumb/2.0)/Math.max(1.0,track-thumb),0.0,1.0);
        int next=(int)Math.round(max*factor);
        if(next!=settingsScroll){settingsScroll=next;refreshLayout();}
    }
    void updateToolListScroll(double mouseY) {
        int max=maxToolScroll();
        if(max==0){toolListScroll=0;return;}
        int track=listScrollbarHeight(),visible=Math.max(1,height-44);
        int thumb=Math.max(12,Math.min(track,(int)Math.round(track*visible/(double)(visible+max))));
        double factor=Math.clamp((mouseY-listScrollbarTop()-thumb/2.0)/Math.max(1.0,track-thumb),0.0,1.0);
        int next=(int)Math.round(max*factor);
        if(next!=toolListScroll){toolListScroll=next;refreshLayout();}
    }
    int recentVisibleCount() {return 4;}
    int recentRowX() {return toolX()+4;}
    int recentRowY() {return 60;}
    int recentClearW() {return 18;}
    int recentGap() {return 3;}
    int recentItemsWidth() {return Math.max(40,toolW()-8);}
    int recentCellWidth() {return Math.max(16,(recentItemsWidth()-recentGap()*(recentVisibleCount()-1))/recentVisibleCount());}
    int recentTrackX() {return recentRowX();}
    int recentTrackY() {return 79;}
    int recentTrackW() {return recentItemsWidth();}
    int maxRecentOffset() {return Math.max(0,RECENT_BLOCKS.size()-recentVisibleCount());}
    void updateRecentScroll(double mouseX) {
        int max=maxRecentOffset();
        if(max==0){recentPage=0;return;}
        double factor=Math.clamp((mouseX-recentTrackX())/Math.max(1.0,recentTrackW()),0.0,1.0);
        int next=(int)Math.round(max*factor);
        if(next!=recentPage){recentPage=next;refreshLayout();}
    }
    void openOptionMenu(String kind,int x,int y,int w){
        String[] choices=OptionMenuChoices.optionMenuLabels(kind);
        optionMenuKind=kind;
        optionMenuX=Math.clamp(x,4,Math.max(4,width-w-4));
        optionMenuY=Math.clamp(y,5,Math.max(5,height-choices.length*18-23));
        optionMenuW=Math.min(w,width-8);
        refreshLayout();
    }

    void selectOptionMenu(int index){
        if(optionMenuKind==null)return;
        switch(optionMenuKind){
            case "harmony" -> {
                String[] values={"analog","complement","triad","split_complement","tetrad","monochrome"};
                SETTINGS.harmony=values[Math.clamp(index,0,values.length-1)];
                SETTINGS.send("terrainfx harmony "+SETTINGS.harmony);
            }
            case "saturation_mode" -> {
                SETTINGS.saturationMode=index==0?"more":"less";
                SETTINGS.send("terrainfx saturation-mode "+SETTINGS.saturationMode);
            }
            case "temperature_mode" -> {
                SETTINGS.temperature=index==0?"warm":"cool";
                SETTINGS.send("terrainfx temperature "+SETTINGS.temperature);
            }
            case "temperature_light" -> {
                SETTINGS.temperatureKeepLight=index==0;
                SETTINGS.send("terrainfx temperature-light "+(SETTINGS.temperatureKeepLight?"keep":"free"));
            }
            case "kernel_shape" -> {
                SETTINGS.squareKernel=index==1;
                SETTINGS.send("terrainfx kernel-shape "+(SETTINGS.squareKernel?"square":"circle"));
            }
            case "brush_shape" -> {
                String[] shapes={"circle","oval","square","rectangle","diamond"};
                SETTINGS.brushShape=shapes[Math.clamp(index,0,shapes.length-1)];
                SETTINGS.send("terrainfx brush-shape "+SETTINGS.brushShape);
            }
            case "source_mask_mode" -> {
                SETTINGS.sourceMask=MaskModeOptions.modeForIndex(index);
                SETTINGS.send("terrainfx source-mask " + SETTINGS.sourceMask);
                savePreferences();
            }
            case "gradient_mode" -> {
                SETTINGS.gradientContinue=index==0;
                SETTINGS.send("terrainfx gradient mode "+(SETTINGS.gradientContinue?"continue":"overwrite"));
            }
            case "gradient_curve" -> {
                String[] values={"linear","soft","ease_in","ease_out","ease_in_out"};
                SETTINGS.gradientCurve=values[Math.clamp(index,0,values.length-1)];
                SETTINGS.send("terrainfx gradient curve "+SETTINGS.gradientCurve);
            }
            case "nature_preset" -> applyNatureQuickPreset(index);
            case "nature_geology" -> {
                SETTINGS.natureGeology=GeologyProfile.MODES[Math.clamp(index,0,GeologyProfile.MODES.length-1)];
                SETTINGS.send("terrainfx nature geology " + SETTINGS.natureGeology);
            }
            case "biome_select" -> {
                int selectedIndex=Math.clamp(index,0,BIOME_IDS.length-1);
                SETTINGS.biome=BIOME_IDS[selectedIndex];
            }
        }
        optionMenuKind=null;refresh();
    }
    void addToolGlyphButton(Tool item,int ignored) { }
    String shortToolLabel(String title) {
        String[] parts = title.split(" ");
        if (parts.length == 0) return "?";
        if (parts.length == 1) return textRenderer == null ? title.substring(0, Math.min(3, title.length())) : title;
        StringBuilder letters = new StringBuilder();
        for (String part : parts) if (!part.isBlank()) letters.append(part.charAt(0));
        return letters.substring(0, Math.min(3, letters.length())).toUpperCase(Locale.ROOT);
    }

    void changeCategory(String label) {
        SETTINGS.category = label;
        listScroll = 0;
        if (!label.equals("Биомы") && !label.equals("Маски")) {
            Tool[] list = tools();
            boolean found = false;
            for (Tool item : list) if (item.id.equals(SETTINGS.tool)) { found = true; break; }
            if (!found && list.length > 0) {
                SETTINGS.rememberToolMaterials();
                if (NatureBrush.isNatureTool(SETTINGS.tool)) SETTINGS.rememberCurrentNatureProfile();
                SETTINGS.tool = list[0].id;
                SETTINGS.activateToolMaterials();
                SETTINGS.syncToolMaterials();
                if (SETTINGS.category.equals("Природа")) { SETTINGS.applyStoredNatureProfile(SETTINGS.tool); applyNatureDefaults(); SETTINGS.syncNatureProfile(); }
                SETTINGS.send("terrainfx studio " + SETTINGS.tool);SETTINGS.syncInternalInfluence();
            }
        }
        refresh();
    }

    void validateSavedGradient() {gradientController.validateSavedGradient();}
    
    // Reinitializing the GUI on resize must not overwrite the user's fallback choice.
    boolean gpuModeInitialized;

    @Override protected void init() {widgetBuilder.init();}

    String maskShort(String value){
        return switch(value){case "custom"->"свои";case "same"->"сем.";case "all"->"все";default->value;};
    }
    
    void rightWidgets() {widgetBuilder.rightWidgets();}
    /** Compact, independently scrollable gradient palette below both checkboxes. */
    void inlineGradientWidgets() {widgetBuilder.inlineGradientWidgets();}
    boolean gradientInlineBarHit(double mx,double my) {
        if(!overGradientList(mx,my) || gradientAdvancedOpen)return false;
        int row=(int)(my-gradientRowsY())/GRADIENT_INLINE_ROW;
        int index=gradientListScroll+row;
        if(index<0 || index>=SETTINGS.gradientStops.size())return false;
        int y=gradientListRowY(index);
        if(!GradientPanelLayout.hitsWeightTrack(y,my))return false;
        int barX=GradientPanelLayout.barX(toolX());
        int barW=GradientPanelLayout.barWidth(toolW());
        if(mx<barX || mx>=barX+barW)return false;
        rememberPalette();weightDrag=index;weightDragInline=true;
        changeWeightInline(index,mx);
        return true;
    }
    void changeWeightInline(int index,double mouseX) {
        if(index<0||index>=SETTINGS.gradientStops.size())return;
        int x=GradientPanelLayout.barX(toolX());
        int w=GradientPanelLayout.barWidth(toolW());
        int percent=(int)Math.round(100*Math.clamp((mouseX-x)/(double)w,0,1));
        List<Integer> adjusted=GradientWeights.set(SETTINGS.gradientStops,SETTINGS.gradientWeights,index,percent);
        SETTINGS.gradientWeights.clear();SETTINGS.gradientWeights.addAll(adjusted);
    }

    void gradientPopupWidgets(){widgetBuilder.gradientPopupWidgets();}

    boolean gradientExtraRow() {return false;}
    int gradientPreviewY() {return stopListY()+visibleStopRows()*STOP_ROW+113;}
    int gradientSoftnessY() {return stopListY()+visibleStopRows()*STOP_ROW+88;}
    void updateGradientSoftness(double mouseX) {
        SETTINGS.gradientSoftness = (int)Math.round(100 * Math.clamp((mouseX - gradientPopupX() - 10) / (gradientPopupWidth() - 20.0), 0.0, 1.0));
    }

    static final String[] IMPORT_MODES={"append","replace","merge","sort"};
    String importModeTitle() {
        return switch(SETTINGS.importMode) {
            case "replace" -> "Заменить";
            case "merge" -> "Смешать";
            case "sort" -> "Добавить+порядок";
            default -> "Добавить";
        };
    }
    void cycleImportMode() {
        int index=java.util.Arrays.asList(IMPORT_MODES).indexOf(SETTINGS.importMode);
        SETTINGS.importMode=IMPORT_MODES[(index+1)%IMPORT_MODES.length];
        paletteNotice="Импорт: "+importModeTitle();
    }
    void toggleWorldComparison() {
        if(SETTINGS.worldPreviewMode.equals("off")) {
            SETTINGS.worldPreviewMode="colors";
            SETTINGS.compareBefore=false; 
        } else SETTINGS.compareBefore=!SETTINGS.compareBefore;
        savePreferences();refresh();
    }

    void cycleWorldPreview() {
        SETTINGS.worldPreviewMode=switch(SETTINGS.worldPreviewMode) {
            case "off" -> "colors";
            case "colors" -> "coverage";
            default -> "off";
        };
        SETTINGS.compareBefore=false;
        savePreferences();refresh();
    }

    void previewWidgets() {widgetBuilder.previewWidgets();}
    
    void drawPalettePatchPreview(DrawContext context) {screenRenderer.drawPalettePatchPreview(context);}
    
    void sampleNearbyPalette() {gradientController.sampleNearbyPalette();}
    void settingsWidgets() {widgetBuilder.settingsWidgets();}
    
    boolean sampleHsvAt(double x,double y) {return hsvController.sampleHsvAt(x,y);}
    int chosenHelpRgb() {return hsvController.chosenHelpRgb();}
    int firstHelpRgb() {return hsvController.firstHelpRgb();}
    int secondHelpRgb() {return hsvController.secondHelpRgb();}
    boolean helpCandidate(String id) {return hsvController.helpCandidate(id);}
    java.util.List<GradientHelp.Sample> eligibleGradientSamples(MinecraftClient current) {return hsvController.eligibleGradientSamples(current);}

    java.util.List<GradientHelp.Match> matchesFor(int rgb, int limit) {return hsvController.matchesFor(rgb,limit);}
    int helpListTop() { return HsvPanelLayout.matchesY(rgbY()); }
    int helpColumns() {
        return HsvPanelLayout.columns(height,helpListTop(),pw(),helpMatches.size());
    }
    int helpVisibleRows() {
        return HsvPanelLayout.visibleMatches(height,helpListTop(),helpColumns(),helpMatches.size());
    }
    int helpCellX(int index) {
        return HsvPanelLayout.cellX(rx(),pw(),helpColumns(),index);
    }
    int helpCellY(int index) {
        return HsvPanelLayout.cellY(helpListTop(),helpColumns(),index);
    }
    int maxHelpScroll() {
        return HsvPanelLayout.maximumScroll(helpMatches.size(),helpVisibleRows());
    }
    void helpWidgets() {widgetBuilder.helpWidgets();}

    void changeHelp(int which,int value) {hsvController.changeHelp(which,value);}
    void importRecommendations() {gradientController.importRecommendations();}
    void presetWidgets() {widgetBuilder.presetWidgets();}

    static String bezierLabel() {
        return switch (SETTINGS.gradientCurve) {
            case "soft" -> "плавный";
            case "ease_in" -> "ускорение";
            case "ease_out" -> "замедление";
            case "ease_in_out" -> "S-кривая";
            default -> "выкл";
        };
    }

    void maskRightWidgets() {widgetBuilder.maskRightWidgets();}
    int heightMaskDrag=-1;
    void updateHeightMaskSlider(int which,double mouseX) {
        int x=rx()+9, width=Math.max(20,pw()-18);
        double progress=Math.clamp((mouseX-x)/(double)width,0.0,1.0);
        int value=-64+(int)Math.round(progress*384.0);
        if(which==0) SETTINGS.natureMinY=Math.min(value,SETTINGS.natureMaxY);
        else SETTINGS.natureMaxY=Math.max(value,SETTINGS.natureMinY);
    }
    void completeHeightMaskSlider() {
        if(heightMaskDrag<0)return;
        SETTINGS.send("terrainfx nature min-y " + SETTINGS.natureMinY);
        SETTINGS.send("terrainfx nature max-y " + SETTINGS.natureMaxY);
        savePreferences();
        heightMaskDrag=-1;
    }

    List<String> maskSelectedEntries() {
        long revision=TexturePaletteAnalyzer.revision();
        if(selectedMaskRevision!=revision || !selectedMaskCache.equals(SETTINGS.sourceBlocks)){
            selectedMaskSorted=SETTINGS.sourceBlocks.stream()
                    .sorted(java.util.Comparator.comparing((String id)->blockLabel(id),String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(java.util.Comparator.naturalOrder())).toList();
            selectedMaskCache=Set.copyOf(SETTINGS.sourceBlocks);selectedMaskRevision=revision;
        }
        return selectedMaskSorted;
    }
    int maskSelectedListTop() { return MaskPageLayout.selectedListTop(SETTINGS.heightMaskEnabled); }
    int maskSelectedListBottom() { return Math.max(maskSelectedListTop()+44, height-18); }
    int maskSelectedListRows() { return MaskPageLayout.selectedListVisibleRows(maskSelectedListTop(), maskSelectedListBottom()); }
    int maskSelectedMaxScroll() { return Math.max(0, maskSelectedEntries().size()-maskSelectedListRows()); }
    void clampMaskSelectedScroll() { maskSelectedScroll=Math.clamp(maskSelectedScroll,0,maskSelectedMaxScroll()); }
    boolean insideMaskSelectedList(double mouseX,double mouseY) {
        int x=rx()+8, w=Math.max(24,pw()-16);
        int top=maskSelectedListTop(), bottom=maskSelectedListBottom();
        return SETTINGS.rightPanel.equals("masks") && mouseX>=x && mouseX<=x+w && mouseY>=top && mouseY<=bottom;
    }

    static void setSourceMode(String nextMode) {
        SETTINGS.sourceMask=nextMode;
        SETTINGS.send("terrainfx source-mask " + nextMode);
        savePreferences();
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.currentScreen instanceof TerrainMorphScreen screen && screen.picker.mode==null)screen.refresh();
    }
    static void clearSourceBlocks() {
        SETTINGS.sourceBlocks.clear();SETTINGS.send("terrainfx source-block clear");savePreferences();
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.currentScreen instanceof TerrainMorphScreen screen && screen.picker.mode==null) {
            screen.maskSelectedScroll=0;
            screen.refresh();
        }
    }
    void openMaskDialog(String chosenMode) {pickerController.openMaskDialog(chosenMode);}
    void closeMaskDialog() {pickerController.closeMaskDialog();}
    BlockPickerState.Layout pickerLayout(){return picker.layout(width,height);}
    int maskModalW(){return pickerLayout().width();}
    int maskModalH(){return pickerLayout().height();}
    int maskModalX(){return pickerLayout().x();}
    int maskModalY(){return pickerLayout().y();}
    int maskColumns(){return pickerLayout().columns();}
    boolean maskGroupMode(){return picker.groupMode();}
    int maskListTop(){return pickerLayout().listTop();}
    int maskRows(){return pickerLayout().rows();}
    List<String> maskBlockEntries(){return picker.entries(maskSearch==null?"":maskSearch.getText(),SETTINGS.showGlazed);}
    void applyMaskGroup(boolean add) {pickerController.applyMaskGroup(add);}
    int maskMaxScroll() { return maskScrollMetrics().maxScroll(); }
    ru.gravityforest.terrainmorph.core.GridScrollbar maskScrollMetrics() {
        return pickerLayout().metrics(maskBlockEntries().size(),picker.scroll);
    }
    int maskCellWidth() {return pickerLayout().cellWidth();}
    int maskTrackX() {return pickerLayout().trackX();}
    int maskTrackY() {return pickerLayout().trackY();}
    void dragMaskScroll(double mouseY) {pickerController.dragMaskScroll(mouseY);}
    boolean modalHit(double x,double y,int a,int b,int w,int h) {
        return x>=a && x<a+w && y>=b && y<b+h;
    }
    boolean clickMaskDialog(Click click) {return pickerController.clickMaskDialog(click);}
    void drawMaskDialog(DrawContext context){BlockPickerRenderer.draw(context,textRenderer,width,height,SETTINGS,picker,maskSearch==null?"":maskSearch.getText(),toolName(),this::itemIcon);}
    String harmonyName() { return switch (SETTINGS.harmony) {
        case "complement" -> "контрастная"; case "triad" -> "триадная";
        case "split_complement" -> "разделённая"; case "tetrad" -> "тетра́да";
        case "monochrome" -> "монохромная"; default -> "аналоговая";
    }; }
    void biomeWidgets() {widgetBuilder.biomeWidgets();}
    static String shortId(String id) {
        String text = id.replace("minecraft:", "");
        return text.length() > 19 ? text.substring(0, 18) + "…" : text;
    }
    static String biomeLabel(String id) {
        for (int i = 0; i < BIOME_IDS.length; i++) {
            if (BIOME_IDS[i].equals(id)) {
                String[] labels = OptionMenuChoices.optionMenuLabels("biome_select");
                if (i < labels.length) return labels[i];
            }
        }
        return shortId(id);
    }
    static final int SLIDER_ROW = EditorSliderLayout.ROW_HEIGHT;

    boolean isNeighborTool() { return ToolSliderCatalog.isNeighborTool(SETTINGS.tool); }
    boolean isDiscreteTool() { return ToolSliderCatalog.isDiscreteTool(SETTINGS.tool); }
    
    int[] activeSliders() { return derivedState.sliders(SETTINGS.tool,SETTINGS.category,SETTINGS.brushShape); }
    boolean natureHeaderRow() {
        return SETTINGS.category.equals("Природа") && !biomeMode();
    }
    int brushShapeButtonY() {
        return EditorToolLayout.shapeY(SETTINGS.tool, biomeMode(), natureHeaderRow());
    }
    int parameterTop() {
        return EditorToolLayout.parametersY(SETTINGS.tool, biomeMode(), natureHeaderRow());
    }
    int actionsY() {return sliderY(activeSliders().length)+4;}
    int sliderLeft() { return toolX() + 4; }
    int sliderWidth() { return toolW() - 16; }
    
    String detailedSliderHelp(int index) { return ToolSliderCatalog.detailedSliderHelp(index,SETTINGS.tool,SETTINGS.brushShape,toolName()); }
    String sliderHint(int index) { return ToolSliderCatalog.sliderHint(index,SETTINGS.tool); }
    String sliderName(int type) { return ToolSliderCatalog.sliderName(type,SETTINGS.brushShape); }
    String sliderValue(int type) { return switch(type) {
        case 0 -> SETTINGS.reach + " б."; case 1 -> SETTINGS.radius + " б.";
        case 2 -> SETTINGS.strength + "%";case 3 -> (2 * SETTINGS.kernel + 1) + "×" + (2 * SETTINGS.kernel + 1);
        case 5 -> SETTINGS.slope+" б.";
        case 7 -> SETTINGS.natureAngle+"°";case 8 -> SETTINGS.natureMoisture+"%";
        case 9 -> SETTINGS.naturePatch+" б.";case 10 -> SETTINGS.natureDetail+"%";
        case 11 -> SETTINGS.natureMinY+"";case 12 -> SETTINGS.natureMaxY+"";case 13 -> SETTINGS.natureSeed+"";
        case 14 -> SETTINGS.natureFeather+"°";case 15 -> SETTINGS.natureStrataThickness+" б.";
        case 16 -> SETTINGS.natureStrataTilt+"";case 17 -> SETTINGS.brushHeight+" б.";
        default -> SETTINGS.saturationSteps+" шт.";
    }; }
    double sliderProgress(int type) { return switch (type) {
        case 0 -> (SETTINGS.reach - 8) / 248.0; case 1 -> (SETTINGS.radius - 1) / 15.0;
        case 2 -> SETTINGS.strength / 100.0;case 3 -> (SETTINGS.kernel - 1) / 2.0;
        case 5 -> SETTINGS.slope/8.0;
        case 7 -> SETTINGS.natureAngle/90.0;case 8 -> SETTINGS.natureMoisture/100.0;
        case 9 -> (SETTINGS.naturePatch-3)/29.0;case 10 -> SETTINGS.natureDetail/100.0;
        case 11 -> (SETTINGS.natureMinY+64)/384.0;case 12 -> (SETTINGS.natureMaxY+64)/384.0;
        case 13 -> SETTINGS.natureSeed/9999.0;case 14 -> SETTINGS.natureFeather/30.0;
        case 15 -> (SETTINGS.natureStrataThickness-2)/22.0;case 16 -> (SETTINGS.natureStrataTilt+8)/16.0;
        case 17 -> (SETTINGS.brushHeight-1)/15.0;
        default -> (SETTINGS.saturationSteps-1)/3.0;
    }; }
    void updateSlider(int type, double x) {
        double progress = Math.clamp((x - sliderLeft()) / sliderWidth(), 0.0, 1.0);
        int old = switch(type) {
            case 0 -> SETTINGS.reach;case 1 -> SETTINGS.radius;case 2 -> SETTINGS.strength;case 3 -> SETTINGS.kernel;
            case 5 -> SETTINGS.slope;case 7 -> SETTINGS.natureAngle;case 8 -> SETTINGS.natureMoisture;
            case 9 -> SETTINGS.naturePatch;case 10 -> SETTINGS.natureDetail;case 11 -> SETTINGS.natureMinY;
            case 12 -> SETTINGS.natureMaxY;case 13 -> SETTINGS.natureSeed;case 14 -> SETTINGS.natureFeather;
            case 15 -> SETTINGS.natureStrataThickness;case 16 -> SETTINGS.natureStrataTilt;
            case 17 -> SETTINGS.brushHeight;default -> SETTINGS.saturationSteps;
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
            case 0 -> SETTINGS.reach=newer;case 1 -> SETTINGS.radius=newer;case 2 -> SETTINGS.strength=newer;
            case 3 -> SETTINGS.kernel=newer;case 5 -> SETTINGS.slope=newer;
            case 6 -> SETTINGS.saturationSteps=newer;case 7 -> SETTINGS.natureAngle=newer;
            case 8 -> SETTINGS.natureMoisture=newer;case 9 -> SETTINGS.naturePatch=newer;case 10 -> SETTINGS.natureDetail=newer;
            case 11 -> SETTINGS.natureMinY=Math.min(newer,SETTINGS.natureMaxY);
            case 12 -> SETTINGS.natureMaxY=Math.max(newer,SETTINGS.natureMinY);
            case 13 -> SETTINGS.natureSeed=newer;case 14 -> SETTINGS.natureFeather=newer;
            case 15 -> SETTINGS.natureStrataThickness=newer;case 16 -> SETTINGS.natureStrataTilt=newer;
            case 17 -> SETTINGS.brushHeight=newer;
        }
        long now = System.nanoTime();
        if (now - lastReachSync > 120_000_000L) {sendSlider(type);lastReachSync=now;}
    }
    void sendSlider(int type) {
        switch(type) {
            case 0 -> SETTINGS.send("terrainfx reach " + SETTINGS.reach);
            case 1 -> SETTINGS.send("terrainfx radius " + SETTINGS.radius);
            case 2 -> SETTINGS.send("terrainfx strength " + SETTINGS.strength);
            case 3 -> SETTINGS.send("terrainfx kernel " + SETTINGS.kernel);
            case 5 -> SETTINGS.send("terrainfx slope " + SETTINGS.slope);
            case 6 -> SETTINGS.send("terrainfx saturation-steps " + SETTINGS.saturationSteps);
            case 7 -> SETTINGS.send("terrainfx nature cliff-angle " + SETTINGS.natureAngle);
            case 8 -> SETTINGS.send("terrainfx nature moisture " + SETTINGS.natureMoisture);
            case 9 -> SETTINGS.send("terrainfx nature patch-size " + SETTINGS.naturePatch);
            case 10 -> SETTINGS.send("terrainfx nature detail " + SETTINGS.natureDetail);
            case 11 -> SETTINGS.send("terrainfx nature min-y " + SETTINGS.natureMinY);
            case 12 -> SETTINGS.send("terrainfx nature max-y " + SETTINGS.natureMaxY);
            case 13 -> SETTINGS.send("terrainfx nature seed " + SETTINGS.natureSeed);
            case 14 -> SETTINGS.send("terrainfx nature feather " + SETTINGS.natureFeather);
            case 15 -> SETTINGS.send("terrainfx nature strata-thickness " + SETTINGS.natureStrataThickness);
            case 16 -> SETTINGS.send("terrainfx nature strata-tilt " + SETTINGS.natureStrataTilt);
            case 17 -> SETTINGS.send("terrainfx brush-height " + SETTINGS.brushHeight);
        }
    }
    int sliderAt(double x, double y) {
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

    boolean isWorld(double x,double y) {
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

    int hsvX() {return rx()+10;}
    int hsvY() {return HsvPanelLayout.PICKER_Y;}
    int hsvSize() {return HsvPanelLayout.pickerSize(pw(),height);}
    int hueY() {return hsvY()+hsvSize()+8;}
    int rgbY() {return hueY()+19;}
    void setPickedRgb(int rgb) {hsvController.setPickedRgb(rgb);}
    void syncPickedRgbFromHsv() {hsvController.syncPickedRgbFromHsv();}
    void setRgbChannel(int channel,double cursorX) {hsvController.setRgbChannel(channel,cursorX);}
    void updateHsvControl(int control,double mx,double my) {hsvController.updateHsvControl(control,mx,my);}
    
    void drawHelpWheel(DrawContext context) {screenRenderer.drawHelpWheel(context);}

    void drawHsvPalettePreview(DrawContext context) {screenRenderer.drawHsvPalettePreview(context);}

    /** Left-side full gradient: order, weight and transition softness of every active stop. */
    void drawGradientTransitionPreview(DrawContext context,int x,int y,int width,int barHeight) {screenRenderer.drawGradientTransitionPreview(context,x,y,width,barHeight);}

    void renderEditorTip(DrawContext context,int mx,int my) {screenRenderer.renderEditorTip(context,mx,my);}

    void drawEnvironmentDialog(DrawContext context) {screenRenderer.drawEnvironmentDialog(context);}
    boolean clickEnvironmentDialog(Click click) {
        NatureEnvironmentDialog.Selection selection = NatureEnvironmentDialog.select(
                width, height, click.x(), click.y());
        switch (selection.action()) {
            case CLOSE -> {natureEnvironmentOpen=false;refreshLayout();}
            case GEOLOGY -> {
                int index=0;
                for(int j=0;j<GeologyProfile.MODES.length;j++)
                    if(GeologyProfile.MODES[j].equals(SETTINGS.natureGeology)){index=j;break;}
                SETTINGS.natureGeology=GeologyProfile.MODES[(index+1)%GeologyProfile.MODES.length];
                SETTINGS.send("terrainfx nature geology " + SETTINGS.natureGeology);
                SETTINGS.send("terrainfx nature grass-mode " + SETTINGS.natureGrassMode);
            }
            case ENVIRONMENT -> {
                SETTINGS.natureEnvironment=selection.environment();
                SETTINGS.send("terrainfx nature environment " + SETTINGS.natureEnvironment);
                SETTINGS.send("terrainfx nature geology " + SETTINGS.natureGeology);
                SETTINGS.send("terrainfx nature grass-mode " + SETTINGS.natureGrassMode);
                natureEnvironmentOpen=false;
                refresh();
            }
            case NONE -> { }
        }
        return true;
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {return inputController.mouseClicked(click,doubled);}
    net.minecraft.util.math.Vec3d cameraForward() {return inputController.cameraForward();}

    @Override public boolean mouseScrolled(double mouseX,double mouseY,double horizontalAmount,double verticalAmount) {return inputController.mouseScrolled(mouseX,mouseY,horizontalAmount,verticalAmount);}

    @Override public void mouseMoved(double x,double y) {inputController.mouseMoved(x,y);}
    @Override public boolean mouseDragged(Click click,double dx,double dy) {return inputController.mouseDragged(click,dx,dy);}
    @Override public boolean mouseReleased(Click click) {return inputController.mouseReleased(click);}
    boolean textInputActive() {
        return getFocused() instanceof TextFieldWidget field && field.isFocused() && field.visible && field.active;
    }
    @Override public void tick() {

        if (client == null) return;
        long handle = client.getWindow().getHandle();
        
        if (cameraController.captured() && (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE
                || GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS)) {
            cameraController.release(client);
        }
        if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE)
            TerrainMorphClient.cancelPaint();
        else if (GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) != GLFW.GLFW_PRESS)
            TerrainMorphClient.stopPaint();
        if (client.player == null) return;
        releaseMovement();
    }
    void releaseMovement() {
        if (client==null) return;
        client.options.forwardKey.setPressed(false); client.options.backKey.setPressed(false);
        client.options.leftKey.setPressed(false);client.options.rightKey.setPressed(false);
        client.options.jumpKey.setPressed(false);client.options.sneakKey.setPressed(false);
    }
    @Override public boolean shouldPause() { return false; }
    @Override public void removed() {
        TerrainMorphClient.cancelPaint();
        gradientCandidateCache.clear(); picker.catalog.clear(); gradientRaster.clear(); itemIconCache.clear();
        EditorRenderMetrics.disable(); EditorGpuBlitTimer.close(); cameraController.release(client); releaseMovement();
        EditorWorldViewportTarget.release(client); EditorFreeCamera.deactivate(client);
        savePreferences(); super.removed();
    }
    boolean altDown() {
        if(client==null)return false;
        long handle=client.getWindow().getHandle();
        return GLFW.glfwGetKey(handle,GLFW.GLFW_KEY_LEFT_ALT)==GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle,GLFW.GLFW_KEY_RIGHT_ALT)==GLFW.GLFW_PRESS;
    }
    boolean controlDown() {
        if (client == null) return false;
        long handle = client.getWindow().getHandle();
        return GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    @Override public boolean keyPressed(KeyInput input) {return inputController.keyPressed(input);}
    @Override public void renderBackground(DrawContext context,int mouseX,int mouseY,float delta) { }
    
    void drawBookFrame(DrawContext context,int x,int y,int w,int h,boolean spine) {screenRenderer.drawBookFrame(context,x,y,w,h,spine);}

    void drawRecommendedMaterialRibbon(DrawContext context,int x,int y,int width,int barHeight) {screenRenderer.drawRecommendedMaterialRibbon(context,x,y,width,barHeight);}

    void drawGradientMaterialRibbon(DrawContext context,int x,int y,int width,int barHeight) {screenRenderer.drawGradientMaterialRibbon(context,x,y,width,barHeight);}

    void renderInlineGradient(DrawContext context) {screenRenderer.renderInlineGradient(context);}

    void renderGradientPopupForeground(DrawContext context,int mouseX,int mouseY,float delta) {screenRenderer.renderGradientPopupForeground(context,mouseX,mouseY,delta);}

    boolean shiftTooltipActive() {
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

    public void updateCameraForWorldFrame(){cameraController.updateFrame(client,!anyModalOpen()&&!textInputActive(),SETTINGS.cameraFlySpeed,shiftTooltipActive(),SETTINGS.invertCamera);}

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {screenRenderer.render(context,mouseX,mouseY,delta);}
    void applyCorrectionSetting(int index) {
        switch(index) {
            case 0 -> {SETTINGS.mode=switch(SETTINGS.mode){case "safe"->"natural";case "natural"->"custom";default->"safe";};SETTINGS.send("terrainfx palette mode "+SETTINGS.mode);}
            case 1 -> SETTINGS.statistic=SETTINGS.statistic==TextureColorMath.Statistic.MEDIAN?TextureColorMath.Statistic.MEAN:TextureColorMath.Statistic.MEDIAN;
            case 2 -> {invalidateHelpMatches();TexturePaletteAnalyzer.scan(MinecraftClient.getInstance(),SETTINGS.statistic);}
            case 3 -> SETTINGS.showGlazed=!SETTINGS.showGlazed;
            case 4 -> {SETTINGS.cameraFlySpeed=SETTINGS.cameraFlySpeed>=120?12:Math.min(120,SETTINGS.cameraFlySpeed+12);savePreferences();}
            case 5 -> SETTINGS.cameraStep=SETTINGS.cameraStep==20?1:Math.min(20,SETTINGS.cameraStep+1);
            case 6 -> SETTINGS.rampSpace=SETTINGS.rampSpace.equals("oklab")?"oklch":"oklab";
            case 7 -> SETTINGS.rampSteps=switch(SETTINGS.rampSteps){case 4->6;case 6->8;case 8->12;default->4;};
            case 8 -> SETTINGS.textureBias=SETTINGS.textureBias>=60?0:SETTINGS.textureBias+15;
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

    void drawManual(DrawContext context){EditorManualRenderer.draw(context,textRenderer,width,height,SETTINGS,manualPage,manualCategoryIndex,manualToolIndex,rebindAction,rebindMessage);}
    void drawReadableText(DrawContext context,net.minecraft.client.font.TextRenderer font,Text text,int x,int y,int color){EditorTextRenderer.drawReadableText(context,font,text,x,y,color);}
    void drawReadableText(DrawContext context,net.minecraft.client.font.TextRenderer font,String text,int x,int y,int color){EditorTextRenderer.drawReadableText(context,font,text,x,y,color);}
    void drawScaledReadableText(DrawContext context,String text,int x,int y,int color,float scale){EditorTextRenderer.drawScaledReadableText(context,textRenderer,text,x,y,color,scale);}
    void drawFittedReadableText(DrawContext context,String text,int x,int y,int width,int color,float scale){EditorTextRenderer.drawFittedReadableText(context,textRenderer,text,x,y,width,color,scale);}
    void drawToolListHeading(DrawContext context,String title,int x,int y,int availableWidth) {screenRenderer.drawToolListHeading(context,title,x,y,availableWidth);}

    /** Wrap notes by actual font pixel width, never painting beyond the tool panel. */
    int drawWrappedPanelText(DrawContext context,String content,int x,int y,
                                     int availableWidth,int bottom,int color) {return screenRenderer.drawWrappedPanelText(context,content,x,y,availableWidth,bottom,color);}

    void drawCompactLabels(DrawContext context) {screenRenderer.drawCompactLabels(context);}
    void drawTabGlyphs(DrawContext context) {screenRenderer.drawTabGlyphs(context);}
    void drawToolGlyphs(DrawContext context) {screenRenderer.drawToolGlyphs(context);}
    void drawVerticalTools(DrawContext context) {screenRenderer.drawVerticalTools(context);}
    void drawCategoryIcons(DrawContext context) {screenRenderer.drawCategoryIcons(context);}
    int toolIndex() {
        Tool[] items=tools();
        for(int i=0;i<items.length;i++) if(items[i].id.equals(SETTINGS.tool)) return i;
        return -1;
    }
}
