package ru.gravityforest.terrainmorph.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import ru.gravityforest.terrainmorph.core.MaskBlockCategories;

final class MaskBlockCatalog {
    private MaskBlockCatalog() { }
    static String blockLabel(String id) {
        Identifier parsed = Identifier.tryParse(id);
        if (parsed == null || !Registries.BLOCK.containsId(parsed)) return id;
        return Registries.BLOCK.get(parsed).getName().getString();
    }
    static boolean catalogEligible(Block block, boolean showGlazed) {
        String name = Registries.BLOCK.getId(block).getPath();
        if (block == Blocks.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR
                || block == Blocks.BEDROCK || block == Blocks.BARRIER || block.getDefaultState().hasBlockEntity()) return false;
        if (name.contains("command_block") || name.contains("spawner") || name.contains("structure")
                || name.contains("portal") || name.contains("glazed_terracotta") && !showGlazed) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.world != null && block.getDefaultState().getFluidState().isEmpty()
                && ru.gravityforest.terrainmorph.core.SurfaceSamplePolicy.brushSurface(
                        block.getDefaultState().isFullCube(mc.world, BlockPos.ORIGIN),
                        block.getDefaultState().isIn(BlockTags.LEAVES))
                && !block.asItem().getDefaultStack().isEmpty();
    }
    /** Scoped to one picker; released on close or resource reload. */
    static final class Session {
        private Object world;
        private long revision=Long.MIN_VALUE;
        private boolean glazed;
        private java.util.Map<String,String> labels=java.util.Map.of();
        private ru.gravityforest.terrainmorph.core.BlockSearchIndex index;
        private ru.gravityforest.terrainmorph.core.BlockSearchIndex get(boolean showGlazed) {
            Object current=MinecraftClient.getInstance().world;
            long nextRevision=TexturePaletteAnalyzer.revision();
            if(index==null||world!=current||glazed!=showGlazed||revision!=nextRevision){
                var names=new java.util.HashMap<String,String>();
                var entries=new ArrayList<ru.gravityforest.terrainmorph.core.BlockSearchIndex.Entry>();
                for(Block block:Registries.BLOCK) {
                    if(!catalogEligible(block,showGlazed))continue;
                    Identifier key=Registries.BLOCK.getId(block);
                    String label=block.getName().getString();
                    names.put(key.toString(),label);
                    entries.add(new ru.gravityforest.terrainmorph.core.BlockSearchIndex.Entry(
                            key.toString(),label,
                            "minecraft".equals(key.getNamespace())&&!key.getPath().contains("glazed_terracotta")));
                }
                index=new ru.gravityforest.terrainmorph.core.BlockSearchIndex(entries,MaskBlockCategories::matches);
                labels=names;world=current;revision=nextRevision;glazed=showGlazed;
            }
            return index;
        }
        List<String> search(String group,String query,boolean showGlazed){return get(showGlazed).search(group,query);}
        List<String> group(String group,boolean showGlazed){return get(showGlazed).group(group);}
        String label(String id,boolean showGlazed){get(showGlazed);String label=labels.get(id);return label==null?id:label;}
        void clear(){index=null;world=null;labels=java.util.Map.of();}
    }
}
