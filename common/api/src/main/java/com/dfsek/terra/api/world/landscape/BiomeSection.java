/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.world.landscape;

import com.dfsek.terra.api.world.biome.Biome;

import java.util.Collection;


/** Which biome there is at each place. */
public interface BiomeSection {
    Biome at(long seed, int x, int z);

    /** Every biome it can give. */
    Collection<Biome> possible();
}
