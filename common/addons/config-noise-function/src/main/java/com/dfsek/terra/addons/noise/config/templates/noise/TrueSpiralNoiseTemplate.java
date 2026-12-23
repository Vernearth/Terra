/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.TrueSpiralNoise;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class TrueSpiralNoiseTemplate extends NoiseTemplate<TrueSpiralNoise> {
  @Value("twists")
  @Default
  private @Meta double twists = 4.0;
  
  @Value("radial-frequency")
  @Default
  private @Meta double radialFreq = 0.15;
  
  @Override
  public NoiseSampler get() {
    TrueSpiralNoise sampler = new TrueSpiralNoise();
    sampler.setFrequency(frequency);
    sampler.setSalt(salt);
    sampler.setTwists(twists);
    sampler.setRadialFreq(radialFreq);
    return sampler;
  }
}
