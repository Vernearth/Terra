/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.world.landscape;

import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.chunk.generation.util.Palette;


/** The blocks of the ground. */
public interface GroundSection {
    /** How many blocks from the air it decides. Below them there is the palette of the biome. */
    int layers();

    /**
     * @param depth solid blocks between this one and the air above. In the ground of the caves -1 is the wall of a tunnel and -2 its roof
     * @param biome the biome whose ground this place has
     *
     * @return where to take the block from, at this depth, or null for the palette of the biome
     */
    Palette at(long seed, int x, int y, int z, int depth, Biome biome);
}
