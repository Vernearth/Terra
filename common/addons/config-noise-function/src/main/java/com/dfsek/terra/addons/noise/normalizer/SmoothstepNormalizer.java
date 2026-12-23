/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.normalizer;

import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * Smooth S-curve between {@code min} and {@code max}: values below {@code min} become -1, above {@code max} become 1,
 * with a smooth (Hermite) transition in between. Good for soft cliffs and mask edges.
 */
public class SmoothstepNormalizer extends Normalizer {
    private final double min;
    private final double inverseRange;

    public SmoothstepNormalizer(NoiseSampler sampler, double min, double max) {
        super(sampler);
        this.min = min;
        this.inverseRange = 1 / (max - min);
    }

    @Override
    public double normalize(double in) {
        double t = (in - min) * inverseRange;
        if(t <= 0) return -1;
        if(t >= 1) return 1;
        return t * t * (3 - 2 * t) * 2 - 1;
    }
}
