/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.DiamondLatticeNoise;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class DiamondLatticeNoiseTemplate extends NoiseTemplate<DiamondLatticeNoise> {
  @Value("diamond-frequency")
  @Default
  private @Meta double diamondFrequency = 0.05;
  
  @Override
  public NoiseSampler get() {
    DiamondLatticeNoise sampler = new DiamondLatticeNoise();
    sampler.setFrequency(frequency);
    sampler.setSalt(salt);
    sampler.setDiamondFrequency(diamondFrequency);
    return sampler;
  }
}
