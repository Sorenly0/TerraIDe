package ru.gravityforest.terrainmorph;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.NatureEnvironment;
import ru.gravityforest.terrainmorph.core.PaintMask;

final class TerrainBrushSettings {
    final UUID owner;
    TerrainBrushSettings(UUID owner) { this.owner = owner; }
    final List<Block> gradientStops = new ArrayList<>(List.of(Blocks.CALCITE, Blocks.TUFF,
            Blocks.STONE, Blocks.DEEPSLATE, Blocks.BLACKSTONE));
    int gradientLimit = ru.gravityforest.terrainmorph.core.GradientLimit.DEFAULT;
    boolean gradientContinue = true;
    // Transient server job progress; NaN keeps legacy preview/command behavior.
    double gradientStrokeProgress = Double.NaN;
    String gradientCurve = "linear";
    int gradientSoftness = 70;
    String gradientCategory = "stone";
    final List<Integer> gradientWeights = new ArrayList<>(List.of(20,20,20,20,20));
    Block paintBlock = Blocks.STONE;
    int radius = 6;
    String brushShape = "circle";
    int brushHeight = 6;
    int reach = 64;
    int kernel = 1;
    int strength = 100;
    int depth = 1;
    int maxSlope = 2;
    String natureEnvironment = NatureEnvironment.AUTO;
    String natureGeology = "auto";
    String natureGrassMode = "natural";
    int natureCliffAngle = 48;
    int natureMoisture = 55;
    int naturePatchSize = 12;
    int natureDetail = 25;
    boolean heightMaskEnabled = false;
    int natureMinY = -64;
    int natureMaxY = 320;
    int natureSeed = 0;
    int natureFeather = 8;
    int natureStrataThickness = 7;
    int natureStrataTilt = 1;
    String source = "all";
    String mode = "safe";
    RgbFilter.Operation operation = RgbFilter.Operation.MEDIAN;
    final Set<Block> custom = new HashSet<>();
    String studioTool = "none";
    String harmony = "analog";
    String temperature = "cool";
    String saturationMode = "more";
    int saturationSteps = 1;
    boolean temperatureKeepLight = true;
    boolean squareKernel = false;
    boolean internalBlocksInfluence = false;
    boolean affectOtherBlocks = true;
    boolean fastChunkWrites = false;
    
    final Set<String> foundationTools = new HashSet<>();
    final Set<String> sourceBlocks = new HashSet<>();
    final Set<String> targetBlocks = new HashSet<>();
    String paintMask = PaintMask.SAME; 
    String sourceMask = PaintMask.ALL;
    String targetMask = PaintMask.SAME;
    int anchor = -1;

    /** Freeze the parameters of a queued paint job while the user adjusts the editor. */
    TerrainBrushSettings snapshot() {
        TerrainBrushSettings copy = new TerrainBrushSettings(owner);
        copy.gradientStops.clear();copy.gradientStops.addAll(gradientStops);
        copy.gradientLimit=gradientLimit;
        copy.gradientContinue=gradientContinue;copy.gradientCurve=gradientCurve;
        copy.gradientSoftness=gradientSoftness;copy.gradientCategory=gradientCategory;
        copy.gradientWeights.clear();copy.gradientWeights.addAll(gradientWeights);
        copy.paintBlock=paintBlock;copy.radius=radius;copy.brushShape=brushShape;
        copy.brushHeight=brushHeight;copy.reach=reach;copy.kernel=kernel;
        copy.strength=strength;copy.depth=depth;copy.maxSlope=maxSlope;
        copy.natureEnvironment=natureEnvironment;copy.natureGeology=natureGeology;
        copy.natureGrassMode=natureGrassMode;copy.natureCliffAngle=natureCliffAngle;
        copy.natureMoisture=natureMoisture;copy.naturePatchSize=naturePatchSize;
        copy.natureDetail=natureDetail;copy.heightMaskEnabled=heightMaskEnabled;
        copy.natureMinY=natureMinY;copy.natureMaxY=natureMaxY;
        copy.natureSeed=natureSeed;copy.natureFeather=natureFeather;
        copy.natureStrataThickness=natureStrataThickness;copy.natureStrataTilt=natureStrataTilt;
        copy.source=source;copy.mode=mode;copy.operation=operation;
        copy.custom.addAll(custom);copy.studioTool=studioTool;copy.harmony=harmony;
        copy.temperature=temperature;copy.saturationMode=saturationMode;
        copy.saturationSteps=saturationSteps;copy.temperatureKeepLight=temperatureKeepLight;
        copy.squareKernel=squareKernel;copy.internalBlocksInfluence=internalBlocksInfluence;
        copy.affectOtherBlocks=affectOtherBlocks;
        copy.fastChunkWrites=fastChunkWrites;
        copy.foundationTools.addAll(foundationTools);
        copy.sourceBlocks.addAll(sourceBlocks);copy.targetBlocks.addAll(targetBlocks);
        copy.paintMask=paintMask;copy.sourceMask=sourceMask;
        copy.targetMask=targetMask;copy.anchor=anchor;
        return copy;
    }
}
