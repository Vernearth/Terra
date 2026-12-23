/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.normalizer;

import com.dfsek.terra.api.noise.NoiseSampler;


/** {@code |x|}, optionally mapped back to [-1, 1] with {@code |x| * 2 - 1}. */
public class AbsNormalizer extends Normalizer {
    private final boolean remap;

    public AbsNormalizer(NoiseSampler sampler, boolean remap) {
        super(sampler);
        this.remap = remap;
    }

    @Override
    public double normalize(double in) {
        double a = Math.abs(in);
        return remap ? a * 2 - 1 : a;
    }
}
