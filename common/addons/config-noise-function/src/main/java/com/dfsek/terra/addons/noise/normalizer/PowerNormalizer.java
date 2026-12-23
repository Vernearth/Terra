/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.normalizer;

import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * Sign-preserving power: {@code sign(x) * |x|^exponent}. Exponents above 1 flatten the middle and sharpen the
 * extremes (rare tall peaks); below 1 push values outward (plateaus).
 */
public class PowerNormalizer extends Normalizer {
    private final double exponent;

    public PowerNormalizer(NoiseSampler sampler, double exponent) {
        super(sampler);
        this.exponent = exponent;
    }

    @Override
    public double normalize(double in) {
        double p = Math.pow(Math.abs(in), exponent);
        return in < 0 ? -p : p;
    }
}
