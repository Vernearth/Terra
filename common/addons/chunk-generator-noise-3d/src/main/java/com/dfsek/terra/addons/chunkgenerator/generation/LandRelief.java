/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.chunkgenerator.generation;

import com.dfsek.terra.addons.chunkgenerator.generation.math.samplers.Sampler3D;
import com.dfsek.terra.addons.chunkgenerator.generation.math.samplers.SamplerProvider;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.Tunnels;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.Waters;
import com.dfsek.terra.addons.chunkgenerator.palette.BiomePaletteInfo;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.properties.PropertyKey;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.api.world.info.WorldProperties;
import com.dfsek.terra.api.world.landscape.Landscape;
import com.dfsek.terra.api.world.landscape.Relief;


/** The land of the generator, from the same samplers the chunks are made of. */
final class LandRelief implements Relief {
  private record World(long getSeed, int getMinHeight, int getMaxHeight) implements WorldProperties {
    @Override
    public Object getHandle() {
      return null;
    }
  }
  
  private final ConfigPack pack;
  private final SamplerProvider samplers;
  private final Waters waters;
  private final Tunnels tunnels;
  private final PropertyKey<BiomePaletteInfo> palettes;
  private volatile int minHeight, maxHeight;
  
  LandRelief(ConfigPack pack, Landscape landscape, SamplerProvider samplers, Waters waters, Tunnels tunnels,
             PropertyKey<BiomePaletteInfo> palettes) {
    this.pack = pack;
    this.samplers = samplers;
    this.waters = waters;
    this.tunnels = tunnels;
    this.palettes = palettes;
    this.minHeight = landscape.minHeight();
    this.maxHeight = landscape.maxHeight();
  }
  
  /** The heights of a world that is being generated, if they are not the ones of the pack: then the samplers of its chunks serve. */
  void heights(WorldProperties world) {
    if (world.getMinHeight() != minHeight || world.getMaxHeight() != maxHeight) {
      minHeight = world.getMinHeight();
      maxHeight = world.getMaxHeight();
    }
  }
  
  @Override
  public boolean isTunnel(long seed, int x, int y, int z) {
    Tunnels.Column tunnel = tunnels == null ? null : tunnels.column(seed, x, z);
    // One that is open to the sky has a roof above the world
    return tunnel != null && tunnel.open(y) && tunnel.roof() < maxHeight && y < surfaces(seed, x >> 4, z >> 4)[(x & 15) << 4 | z & 15];
  }
  
  @Override
  public int[] surfaces(long seed, int chunkX, int chunkZ) {
    if (SamplerProvider.shaping()) throw circle();
    World world = new World(seed, minHeight, maxHeight);
    Sampler3D sampler;
    try {
      sampler = samplers.getChunk(chunkX, chunkZ, world, pack.getBiomeProvider());
    } catch (IllegalStateException e) {
      // What a cache says when something needs itself.
      throw "Recursive update".equals(e.getMessage()) ? circle() : e;
    }
    Waters.Chunk pools = waters == null ? null : waters.chunk(seed, chunkX << 4, chunkZ << 4, world.getMinHeight);
    int[] out = new int[256];
    BiomeProvider biomes = pack.getBiomeProvider();
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        int y = Math.min(world.getMaxHeight - 1, sampler.top(x, z));
        while (y > world.getMinHeight && sampler.sample(x, y, z) <= 0) y--;
        Tunnels.Column tunnel = tunnel(seed, (chunkX << 4) + x, (chunkZ << 4) + z);
        if (tunnel != null) {
          // What runs under the land is not seen from it
          if (tunnel.covered(y)) {
            out[x << 4 | z] = y;
            continue;
          }
          y = tunnel.surface(y);
        }
        // A lake cuts the land above it, and the shore rises to hold the water
        if (pools != null && pools.column(x, z)) {
          y = pools.level() == Waters.NONE
              ? Math.max(y, pools.dam(biomes.getBiome((chunkX << 4) + x, y + 1, (chunkZ << 4) + z, seed).getContext().get(palettes).seaLevel()))
              : Math.min(y, pools.level() - 1);
        }
        out[x << 4 | z] = y;
      }
    }
    return out;
  }
  
  private Tunnels.Column tunnel(long seed, int x, int z) {
    return tunnels == null ? null : tunnels.column(seed, x, z);
  }
  
  @Override
  public int layers(long seed, int x, int z) {
    int layers = waters == null ? Waters.NONE : waters.layers(seed, x, z, minHeight);
    return layers == Waters.NONE ? DRY : layers;
  }
  
  @Override
  public int[] waters(long seed, int chunkX, int chunkZ, int[] surfaces) {
    int[] out = surfaces.clone();
    BiomeProvider biomes = pack.getBiomeProvider();
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        int cx = (chunkX << 4) + x, cz = (chunkZ << 4) + z, ground = out[x << 4 | z], level = DRY;
        BiomePaletteInfo info = biomes.getBiome(cx, ground + 1, cz, seed).getContext().get(palettes);
        int sea = info.seaLevel();
        if (ground < sea && !info.ocean().get(0, cx, sea, cz, seed).isAir()) level = sea;
        Tunnels.Column tunnel = tunnel(seed, cx, cz);
        if (waters != null && (tunnel == null || !tunnel.covered(ground))) level = Math.max(level, waters.level(seed, cx, cz, minHeight));
        out[x << 4 | z] = level < minHeight ? DRY : level;
      }
    }
    return out;
  }
  
  private static IllegalStateException circle() {
    return new IllegalStateException("surface, slope, facing, shade, wind, moisture, waterLevel and waterDistance can't be used in what shapes the land or decides " +
                                     "the biomes: they would need themselves. They are for ground, plants, palettes and features.");
  }
}
