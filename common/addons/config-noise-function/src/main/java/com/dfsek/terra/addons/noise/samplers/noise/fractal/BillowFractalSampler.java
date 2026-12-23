/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.samplers.noise.fractal;

import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.MathUtil;


/**
 * Billow fractal: every octave is folded with {@code |n| * 2 - 1}, which gives rounded, puffy shapes (clouds, dunes,
 * rolling hills). The inverse of {@link RidgedFractalSampler}.
 */
public class BillowFractalSampler extends FractalNoiseFunction {
    public BillowFractalSampler(NoiseSampler input) {
        super(input);
    }

    @Override
    public double getNoiseRaw(long seed, double x, double y) {
        double sum = 0;
        double amp = fractalBounding;
        for(int i = 0; i < octaves; i++) {
            double noise = Math.abs(input.noise(seed++, x, y)) * 2 - 1;
            sum += noise * amp;
            amp *= MathUtil.lerp(weightedStrength, 1.0, (noise + 1) * 0.5);
            x *= lacunarity;
            y *= lacunarity;
            amp *= gain;
        }
        return sum;
    }

    @Override
    public double getNoiseRaw(long seed, double x, double y, double z) {
        double sum = 0;
        double amp = fractalBounding;
        for(int i = 0; i < octaves; i++) {
            double noise = Math.abs(input.noise(seed++, x, y, z)) * 2 - 1;
            sum += noise * amp;
            amp *= MathUtil.lerp(weightedStrength, 1.0, (noise + 1) * 0.5);
            x *= lacunarity;
            y *= lacunarity;
            z *= lacunarity;
            amp *= gain;
        }
        return sum;
    }
}
