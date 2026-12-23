/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.GravityWellNoise;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class GravityWellNoiseTemplate extends NoiseTemplate<GravityWellNoise> {
  @Value("strength")
  @Default
  private @Meta double strength = 0.002;
  
  @Override
  public NoiseSampler get() {
    GravityWellNoise sampler = new GravityWellNoise();
    sampler.setFrequency(frequency);
    sampler.setSalt(salt);
    sampler.setStrength(strength);
    return sampler;
  }
}
