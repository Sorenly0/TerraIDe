package ru.gravityforest.terrainmorph;

import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.Block;
import net.minecraft.registry.Registries;

/** Registry block identifiers are immutable for the lifetime of a Minecraft world. */
final class BlockIdCache {
    private static final ConcurrentHashMap<Block, String> IDS = new ConcurrentHashMap<>();

    private BlockIdCache() { }

    static String id(Block block) {
        return IDS.computeIfAbsent(block, value -> Registries.BLOCK.getId(value).toString());
    }
}
