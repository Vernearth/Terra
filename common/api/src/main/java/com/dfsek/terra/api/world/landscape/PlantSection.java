/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.world.landscape;

import com.dfsek.terra.api.structure.feature.Feature;
import com.dfsek.terra.api.world.WritableWorld;
import com.dfsek.terra.api.world.biome.Biome;

import java.util.List;


/** What to plant in each column. */
public interface PlantSection {
    /** Stands for the plants the biome has in this stage. */
    Feature OF_THE_BIOME = null;

    /**
     * What to plant, in order.
     *
     * @param surface the height of the ground, from {@link Relief}
     * @param biome   the biome whose plants this place has
     * @param near    whether something that is built can be close: false saves looking for it
     */
    List<Feature> at(long seed, WritableWorld world, int x, int z, int surface, Biome biome, boolean near);
}
