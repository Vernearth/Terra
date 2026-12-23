/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.world.landscape;
import com.dfsek.terra.api.noise.NoiseSampler;

import java.util.Map;


/** What a landscape has, for the tools that show it. */
public interface Overview {
    /** Every value of a column that the file calculates, by name. */
    Map<String, NoiseSampler> maps();

    /** What is known of a column, ready to be read. */
    Map<String, String> at(long seed, int x, int z);

    /** The milliseconds of the slowest square of each region so far. */
    Map<String, Double> regions();
}
