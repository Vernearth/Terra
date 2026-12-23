/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.VortexFieldNoise;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class VortexFieldNoiseTemplate extends NoiseTemplate<VortexFieldNoise> {
  @Value("vortex-frequency")
  @Default
  private @Meta double vortexFrequency = 0.02;
  
  @Override
  public NoiseSampler get() {
    VortexFieldNoise sampler = new VortexFieldNoise();
    sampler.setFrequency(frequency);
    sampler.setSalt(salt);
    sampler.setVortexFrequency(vortexFrequency);
    return sampler;
  }
}
