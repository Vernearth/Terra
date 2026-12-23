/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.normalizer;

import com.dfsek.terra.api.noise.NoiseSampler;


/** {@code -x}: swaps peaks and valleys. */
public class InvertNormalizer extends Normalizer {
    public InvertNormalizer(NoiseSampler sampler) {
        super(sampler);
    }

    @Override
    public double normalize(double in) {
        return -in;
    }
}
