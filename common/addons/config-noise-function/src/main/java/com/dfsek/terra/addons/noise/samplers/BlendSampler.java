/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.samplers;

import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * Blends two samplers using a third as the mask: where {@code control <= min} the result is {@code a}, where
 * {@code control >= max} it is {@code b}, and in between both are mixed with a smooth curve. Only the sampler(s)
 * that actually contribute are evaluated.
 */
public class BlendSampler implements NoiseSampler {
    private final NoiseSampler a;
    private final NoiseSampler b;
    private final NoiseSampler control;
    private final double min;
    private final double inverseRange;

    public BlendSampler(NoiseSampler a, NoiseSampler b, NoiseSampler control, double min, double max) {
        this.a = a;
        this.b = b;
        this.control = control;
        this.min = min;
        this.inverseRange = 1 / (max - min);
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    @Override
    public double noise(long seed, double x, double y) {
        double t = (control.noise(seed, x, y) - min) * inverseRange;
        if(t <= 0) return a.noise(seed, x, y);
        if(t >= 1) return b.noise(seed, x, y);
        double va = a.noise(seed, x, y);
        return va + (b.noise(seed, x, y) - va) * smooth(t);
    }

    @Override
    public double noise(long seed, double x, double y, double z) {
        double t = (control.noise(seed, x, y, z) - min) * inverseRange;
        if(t <= 0) return a.noise(seed, x, y, z);
        if(t >= 1) return b.noise(seed, x, y, z);
        double va = a.noise(seed, x, y, z);
        return va + (b.noise(seed, x, y, z) - va) * smooth(t);
    }
}
