/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.chunkgenerator.generation.math.samplers;

import com.dfsek.terra.addons.chunkgenerator.config.noise.BiomeNoiseProperties;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.NaturalSettings;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.addons.chunkgenerator.generation.math.interpolation.*;
import com.dfsek.terra.api.properties.PropertyKey;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;


public class Sampler3D {
  private final ChunkInterpolator interpolator;
  private final ElevationInterpolator elevationInterpolator;
  
  // (6) erosion: 2D density removed per column; null when off (vanilla path).
  private final NoiseSampler erosion;
  private final double erosionStrength;
  private final double[] erosionCache;
  private final int xOrigin, zOrigin;
  private final long seed;
  
  public Sampler3D(int x, int z, long seed, int minHeight, int maxHeight, BiomeProvider provider, int elevationSmooth,
                   PropertyKey<BiomeNoiseProperties> noisePropertiesKey, int maxBlend) {
    this(x, z, seed, minHeight, maxHeight, provider, elevationSmooth, noisePropertiesKey, maxBlend, NaturalSettings.OFF);
  }
  
  public Sampler3D(int x, int z, long seed, int minHeight, int maxHeight, BiomeProvider provider, int elevationSmooth,
                   PropertyKey<BiomeNoiseProperties> noisePropertiesKey, int maxBlend, NaturalSettings natural) {
    this.interpolator = new ChunkInterpolator(seed, x, z, provider,
      minHeight, maxHeight, noisePropertiesKey, maxBlend, natural);
    this.elevationInterpolator = new ElevationInterpolator(seed, x, z, provider, elevationSmooth, noisePropertiesKey);
    this.erosion = natural.erosion();
    this.erosionStrength = natural.erosionStrength();
    this.xOrigin = x << 4;
    this.zOrigin = z << 4;
    this.seed = seed;
    if(erosion != null) {
      erosionCache = new double[256];
      for(int i = 0; i < 256; i++) {
        erosionCache[i] = erosion.noise(seed, xOrigin + (i & 15), zOrigin + (i >> 4)) * erosionStrength;
      }
    } else {
      erosionCache = null;
    }
  }
  
  /** For a sampler that takes its values from {@code other}. */
  protected Sampler3D(Sampler3D other) {
    this.interpolator = other.interpolator;
    this.elevationInterpolator = other.elevationInterpolator;
    this.erosion = other.erosion;
    this.erosionStrength = other.erosionStrength;
    this.erosionCache = other.erosionCache;
    this.xOrigin = other.xOrigin;
    this.zOrigin = other.zOrigin;
    this.seed = other.seed;
  }
  
  private double erosionAt(int x, int z) {
    if(x >= 0 && x < 16 && z >= 0 && z < 16) return erosionCache[x | (z << 4)];
    return erosion.noise(seed, xOrigin + x, zOrigin + z) * erosionStrength;
  }
  
  public double sample(double x, double y, double z) {
    double value = interpolator.getNoise(x, y, z) + elevationInterpolator.getElevation((int) Math.round(x), (int) Math.round(z));
    if(erosion != null) value -= erosionAt((int) Math.round(x), (int) Math.round(z));
    return value;
  }
  
  public double sample(int x, int y, int z) {
    double value = interpolator.getNoise(x, y, z) + elevationInterpolator.getElevation(x, z);
    if(erosion != null) value -= erosionAt(x, z);
    return value;
  }
  
  /** The first height with only air above it in a column of the chunk. */
  public int top(int x, int z) {
    double added = elevationInterpolator.getElevation(x, z);
    if(erosion != null) added -= erosionAt(x, z);
    return interpolator.top(x, z, added);
  }
}
