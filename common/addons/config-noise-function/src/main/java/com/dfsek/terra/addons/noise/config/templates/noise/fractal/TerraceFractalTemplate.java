/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise.fractal;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.fractal.TerraceFractalSampler;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class TerraceFractalTemplate extends FractalTemplate<TerraceFractalSampler> {
  
  // steps
  @Value("steps")
  @Default
  protected @Meta int steps = 3;
  
  @Override
  public NoiseSampler get() {
    TerraceFractalSampler sampler = new TerraceFractalSampler(function);
    sampler.setGain(fractalGain);
    sampler.setLacunarity(fractalLacunarity);
    sampler.setOctaves(octaves);
    sampler.setWeightedStrength(weightedStrength);
    sampler.setSteps(steps);
    return sampler;
  }
}
