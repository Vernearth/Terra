/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise.fractal;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.samplers.noise.fractal.SpiralFoldFractalSampler;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

public class SpiralFoldFractalTemplate extends FractalTemplate<SpiralFoldFractalSampler> {
  
  @Value("spiral-strength")
  @Default
  protected @Meta double spiralStrength = 0.5;
  
  @Override
  public NoiseSampler get() {
    SpiralFoldFractalSampler sampler = new SpiralFoldFractalSampler(function);
    sampler.setGain(fractalGain);
    sampler.setLacunarity(fractalLacunarity);
    sampler.setOctaves(octaves);
    sampler.setWeightedStrength(weightedStrength);
    sampler.setSpiralStrength(spiralStrength);
    return sampler;
  }
}
