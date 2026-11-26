package ru.gravityforest.terrainmorph.core;

import java.util.Set;

/**
 * Strict whitelist for the experimental chunk writer. Only inert, opaque,
 * non-ticking vanilla construction materials are eligible. This is intentionally
 * NOT a general "isFullCube" shortcut: full cubes may still have block entities,
 * physics, light, random ticks or callbacks. Unknown and modded blocks fall back
 * to Minecraft's world.setBlockState() implementation.
 */
public final class DirectChunkWritePolicy {
    private static final Set<String> MATERIALS = Set.of(
            "minecraft:stone", "minecraft:andesite", "minecraft:granite", "minecraft:diorite",
            "minecraft:polished_andesite", "minecraft:polished_granite", "minecraft:polished_diorite",
            "minecraft:cobblestone", "minecraft:mossy_cobblestone",
            "minecraft:stone_bricks", "minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks",
            "minecraft:tuff", "minecraft:polished_tuff", "minecraft:tuff_bricks",
            "minecraft:calcite", "minecraft:dripstone_block", "minecraft:deepslate",
            "minecraft:cobbled_deepslate", "minecraft:polished_deepslate",
            "minecraft:deepslate_bricks", "minecraft:deepslate_tiles",
            "minecraft:blackstone", "minecraft:polished_blackstone", "minecraft:polished_blackstone_bricks",
            "minecraft:basalt", "minecraft:smooth_basalt", "minecraft:terracotta",
            "minecraft:white_terracotta",
            "minecraft:orange_terracotta", "minecraft:magenta_terracotta", "minecraft:light_blue_terracotta",
            "minecraft:yellow_terracotta", "minecraft:lime_terracotta", "minecraft:pink_terracotta",
            "minecraft:gray_terracotta", "minecraft:light_gray_terracotta", "minecraft:cyan_terracotta",
            "minecraft:purple_terracotta", "minecraft:blue_terracotta", "minecraft:brown_terracotta",
            "minecraft:green_terracotta", "minecraft:red_terracotta", "minecraft:black_terracotta",
            "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:rooted_dirt", "minecraft:podzol"
    );

    private DirectChunkWritePolicy() { }

    public static boolean allows(boolean enabled, boolean neighborUpdates,
                                 String beforeId, String afterId) {
        return enabled && !neighborUpdates && beforeId != null && afterId != null
                && !beforeId.equals(afterId)
                && MATERIALS.contains(beforeId) && MATERIALS.contains(afterId);
    }
}
