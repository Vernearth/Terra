/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.WaveInterferenceNoise;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class WaveInterferenceNoiseTemplate extends NoiseTemplate<WaveInterferenceNoise> {
  @Value("frequency-x")
  @Default
  private @Meta double frequencyX = 0.05;
  
  @Value("frequency-y")
  @Default
  private @Meta double frequencyY = 0.07;
  
  @Value("frequency-z")
  @Default
  private @Meta double frequencyZ = 0.09;
  
  @Override
  public NoiseSampler get() {
    WaveInterferenceNoise sampler = new WaveInterferenceNoise();
    sampler.setFrequency(frequency);
    sampler.setSalt(salt);
    sampler.setFreqX(frequencyX);
    sampler.setFreqY(frequencyY);
    sampler.setFreqZ(frequencyZ);
    return sampler;
  }
}
