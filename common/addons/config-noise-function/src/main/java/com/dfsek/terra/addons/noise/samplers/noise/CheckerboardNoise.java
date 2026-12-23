/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.samplers.noise;

/**
 * Checkerboard: 1 or -1 in alternating cells of size {@code 1 / frequency}. Useful as a mask (plazas, farm plots,
 * striped biomes) or combined with other samplers.
 */
public class CheckerboardNoise extends NoiseFunction {
    @Override
    public double getNoiseRaw(long seed, double x, double y) {
        return ((Math.floorMod((long) Math.floor(x) + (long) Math.floor(y), 2L)) == 0) ? 1 : -1;
    }

    @Override
    public double getNoiseRaw(long seed, double x, double y, double z) {
        return ((Math.floorMod((long) Math.floor(x) + (long) Math.floor(y) + (long) Math.floor(z), 2L)) == 0) ? 1 : -1;
    }
}
