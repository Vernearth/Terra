/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise;

import com.dfsek.terra.addons.noise.samplers.noise.CheckerboardNoise;
import com.dfsek.terra.api.noise.NoiseSampler;


public class CheckerboardNoiseTemplate extends NoiseTemplate<CheckerboardNoise> {
    @Override
    public NoiseSampler get() {
        CheckerboardNoise sampler = new CheckerboardNoise();
        sampler.setFrequency(frequency);
        sampler.setSalt(salt);
        return sampler;
    }
}
