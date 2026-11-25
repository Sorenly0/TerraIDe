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
    static List<String> search(String group, String query, boolean showGlazed) {
        List<String> candidates = new ArrayList<>();
        for (Block block : Registries.BLOCK) {
            if (!catalogEligible(block, showGlazed)) continue;
            String id = Registries.BLOCK.getId(block).toString();
            if (MaskBlockCategories.matches(group, id)
                    && (query.isEmpty() || id.contains(query)
                    || blockLabel(id).toLowerCase(Locale.ROOT).contains(query))) candidates.add(id);
        }
        candidates.sort(Comparator.comparing(MaskBlockCatalog::blockLabel).thenComparing(String::compareTo));
        return List.copyOf(candidates);
    }

    static List<String> group(String category, boolean showGlazed) {
        List<String> ids = new ArrayList<>();
        for (Block block : Registries.BLOCK) {
            if (!catalogEligible(block, showGlazed)) continue;
            Identifier key = Registries.BLOCK.getId(block);
            if (!"minecraft".equals(key.getNamespace()) || key.getPath().contains("glazed_terracotta")) continue;
            if (MaskBlockCategories.matches(category, key.toString())) ids.add(key.toString());
        }
        ids.sort(String::compareTo);
        return List.copyOf(ids);
    }
}
