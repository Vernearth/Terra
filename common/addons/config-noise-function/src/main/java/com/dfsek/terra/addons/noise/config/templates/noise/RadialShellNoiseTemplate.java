/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.RadialShellNoise;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class RadialShellNoiseTemplate extends NoiseTemplate<RadialShellNoise> {
  @Value("radial-frequency")
  @Default
  private @Meta double radialFrequency = 0.1;
  
  @Override
  public NoiseSampler get() {
    RadialShellNoise sampler = new RadialShellNoise();
    sampler.setFrequency(frequency);
    sampler.setSalt(salt);
    sampler.setRadialFrequency(radialFrequency);
    return sampler;
  }
}
