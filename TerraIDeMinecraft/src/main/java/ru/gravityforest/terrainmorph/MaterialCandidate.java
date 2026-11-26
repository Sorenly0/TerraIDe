package ru.gravityforest.terrainmorph;

import net.minecraft.block.Block;
import ru.gravityforest.terrainmorph.core.ColorScience;

record MaterialCandidate(Block block, int rgb, ColorScience.Lab lab, String family, String id) { }
