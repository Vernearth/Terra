/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.MoirePatternNoise;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class MoirePatternNoiseTemplate extends NoiseTemplate<MoirePatternNoise> {
  @Value("frequency-1")
  @Default
  private @Meta double f1 = 0.07;
  
  @Value("frequency-2")
  @Default
  private @Meta double f2 = 0.073;
  
  @Override
  public NoiseSampler get() {
    MoirePatternNoise sampler = new MoirePatternNoise();
    sampler.setFrequency(frequency);
    sampler.setSalt(salt);
    sampler.setF1(f1);
    sampler.setF2(f2);
    return sampler;
  }
}
