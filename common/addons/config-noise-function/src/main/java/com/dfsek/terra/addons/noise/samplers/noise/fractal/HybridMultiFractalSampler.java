/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.samplers.noise.fractal;

import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * Hybrid multifractal (Musgrave): each octave is weighted by the octaves before it, so low areas stay smooth while
 * high areas get rough detail - valleys with craggy peaks. {@code offset} raises the signal before weighting; higher
 * values give rougher terrain. The result is mapped back to [-1, 1].
 */
public class HybridMultiFractalSampler extends FractalNoiseFunction {
    private double offset = 0.7;

    public HybridMultiFractalSampler(NoiseSampler input) {
        super(input);
    }

    public void setOffset(double offset) {
        this.offset = offset;
    }

    private double finish(double result) {
        // the largest possible sum is (1 + offset) * sum(amp) = (1 + offset) / fractalBounding
        double v = result * fractalBounding / (1 + offset) * 2 - 1;
        return v < -1 ? -1 : (v > 1 ? 1 : v);
    }

    @Override
    public double getNoiseRaw(long seed, double x, double y) {
        double amp = 1;
        double result = (input.noise(seed++, x, y) + offset) * amp;
        double weight = result;
        for(int i = 1; i < octaves; i++) {
            x *= lacunarity;
            y *= lacunarity;
            amp *= gain;
            if(weight > 1) weight = 1;
            double signal = (input.noise(seed++, x, y) + offset) * amp;
            result += weight * signal;
            weight *= signal;
        }
        return finish(result);
    }

    @Override
    public double getNoiseRaw(long seed, double x, double y, double z) {
        double amp = 1;
        double result = (input.noise(seed++, x, y, z) + offset) * amp;
        double weight = result;
        for(int i = 1; i < octaves; i++) {
            x *= lacunarity;
            y *= lacunarity;
            z *= lacunarity;
            amp *= gain;
            if(weight > 1) weight = 1;
            double signal = (input.noise(seed++, x, y, z) + offset) * amp;
            result += weight * signal;
            weight *= signal;
        }
        return finish(result);
    }
}
