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
import com.dfsek.terra.api.world.chunk.generation.util.Palette;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.*;

/**
 * A class representation of a "slice" of the world.
 * Used to get a section of blocks, based on the depth at which they are found.
 */
public class PaletteImpl implements Palette {
  private final PaletteLayer[] layers;
  
  public PaletteImpl(List<PaletteLayerHolder> layers, NoiseSampler defaultSampler) {
    List<PaletteLayer> layerArray = new ObjectArrayList<>();
    
    for (PaletteLayerHolder holder : layers) {
      PaletteLayer layer;
      ProbabilityCollection<BlockState> materials = holder.layer();
      NoiseSampler sampler = holder.sampler() == null ? defaultSampler : holder.sampler();
      layer = new PaletteLayer(materials, sampler);
      for (int i = 0; i < holder.size(); i++)
        layerArray.add(layer);
    }
    
    this.layers = layerArray.toArray(new PaletteLayer[0]);
  }
  
  @Override
  public BlockState get(int layer, double x, double y, double z, long seed) {
    int idx = layer < layers.length ? layer : layers.length - 1;
    return layers[idx].get(x, y, z, seed);
  }
  
  static class PaletteLayer {
    private final NoiseSampler sampler;
    private final ProbabilityCollection<BlockState> collection;
    
    public PaletteLayer(ProbabilityCollection<BlockState> type, NoiseSampler sampler) {
      this.sampler = sampler;
      this.collection = type;
    }
    
    public BlockState get(double x, double y, double z, long seed) {
      return this.collection.get(sampler, x, y, z, seed);
    }
  }
}
