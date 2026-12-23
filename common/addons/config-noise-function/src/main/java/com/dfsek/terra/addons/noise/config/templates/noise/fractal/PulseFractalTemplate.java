/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise.fractal;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.fractal.PulseFractalSampler;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class PulseFractalTemplate extends FractalTemplate<PulseFractalSampler> {
  
  @Value("pulse-frequency")
  @Default
  protected @Meta double pulseFrequency = 6.0;
  
  @Override
  public NoiseSampler get() {
    PulseFractalSampler sampler = new PulseFractalSampler(function);
    sampler.setGain(fractalGain);
    sampler.setLacunarity(fractalLacunarity);
    sampler.setOctaves(octaves);
    sampler.setWeightedStrength(weightedStrength);
    sampler.setPulseFrequency(pulseFrequency);
    return sampler;
  }
}
