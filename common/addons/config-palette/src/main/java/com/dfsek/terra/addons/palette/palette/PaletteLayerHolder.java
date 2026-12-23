/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.palette.palette;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.collection.ProbabilityCollection;
import org.jetbrains.annotations.NotNull;


public record PaletteLayerHolder(ProbabilityCollection<BlockState> layer, NoiseSampler sampler, int size) {
  public PaletteLayerHolder(@NotNull ProbabilityCollection<BlockState> layer, NoiseSampler sampler, int size) {
    this.layer = layer;
    this.sampler = sampler;
    this.size = size;
  }
  
  @Override
  @NotNull
  public ProbabilityCollection<BlockState> layer() {
    return layer;
  }
}
