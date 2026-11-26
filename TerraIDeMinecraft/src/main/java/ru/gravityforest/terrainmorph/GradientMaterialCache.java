package ru.gravityforest.terrainmorph;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import ru.gravityforest.terrainmorph.core.GradientDither;

import static ru.gravityforest.terrainmorph.GradientPaletteCommands.validGradientBlock;
import static ru.gravityforest.terrainmorph.MaterialCandidateSelector.targetAllowed;

/** Per-stroke gradient material selection, independent of the number of painted voxels.
 *  Each distinct source block receives one compatible palette with precomputed bands. */
final class GradientMaterialCache {
    record Selection(List<Block> stops, GradientDither.Prepared dither) {
        boolean empty() { return stops.isEmpty(); }
        Block at(double progress,int x,int y,int z) {
            return stops.get(dither.index(progress,x,y,z));
        }
    }

    private final List<Block> activeStops;
    private final List<Integer> activeWeights;
    private final TerrainBrushSettings settings;
    private final Map<Block,Selection> bySource = new HashMap<>();

    GradientMaterialCache(ServerWorld world,TerrainBrushSettings settings) {
        this.settings = settings;
        List<Block> stops = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        for(int i=0;i<settings.gradientStops.size();i++) {
            Block candidate=settings.gradientStops.get(i);
            if(i<settings.gradientWeights.size() && settings.gradientWeights.get(i)>0
                    && validGradientBlock(candidate,world)) {
                stops.add(candidate);
                weights.add(settings.gradientWeights.get(i));
            }
        }
        this.activeStops=List.copyOf(stops);
        this.activeWeights=List.copyOf(weights);
    }

    List<Block> activeStops() { return activeStops; }

    Selection forSource(Block source) {
        return bySource.computeIfAbsent(source, this::createSelection);
    }

    private Selection createSelection(Block source) {
        String originalId=Registries.BLOCK.getId(source).toString();
        List<Block> stops=new ArrayList<>();
        List<Integer> weights=new ArrayList<>();
        for(int i=0;i<activeStops.size();i++) {
            Block candidate=activeStops.get(i);
            if(targetAllowed(settings,originalId,Registries.BLOCK.getId(candidate).toString())) {
                stops.add(candidate);
                weights.add(activeWeights.get(i));
            }
        }
        if(stops.isEmpty())return new Selection(List.of(),null);
        return new Selection(List.copyOf(stops),GradientDither.prepare(weights,settings.gradientSoftness));
    }
}
