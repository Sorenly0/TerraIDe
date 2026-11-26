package ru.gravityforest.terrainmorph;

import net.minecraft.block.BlockState;
import ru.gravityforest.terrainmorph.core.IdentityDecisionMemo;
import ru.gravityforest.terrainmorph.core.SourceBlockMask;

import static ru.gravityforest.terrainmorph.MaterialCandidateSelector.isUnsafe;

/**
 * Caches only position-INDEPENDENT eligibility properties during one stroke.
 * Full-cube geometry and height masks are always checked at the actual position.
 * BlockState is identity-stable within Minecraft's state manager.
 */
final class SourceEligibilityMemo {
    private final IdentityDecisionMemo<BlockState> decisions = new IdentityDecisionMemo<>();

    boolean allows(BlockState state, TerrainBrushSettings settings) {
        Boolean cached = decisions.get(settings,state);
        if (cached != null) return cached;
        boolean allowed = !isUnsafe(state.getBlock())
                && !state.hasBlockEntity()
                && state.getFluidState().isEmpty()
                && SourceBlockMask.allowsWithSource(settings.sourceMask,settings.sourceBlocks,
                        BlockIdCache.id(state.getBlock()),settings.source,
                        ColorCatalog.isNatural(state.getBlock()));
        decisions.put(state,allowed);
        return allowed;
    }
}
