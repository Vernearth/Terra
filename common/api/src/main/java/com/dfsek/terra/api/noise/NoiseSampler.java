/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.noise;


import com.dfsek.terra.api.util.vector.*;


public interface NoiseSampler {
  static NoiseSampler ZERO = new NoiseSampler() {
    @Override
    public double noise(long seed, double x, double y) {
      return 0;
    }
    
    @Override
    public double noise(long seed, double x, double y, double z) {
      return 0;
    }
  };
  
  static NoiseSampler zero() {
    return ZERO;
  }
  
  default double noise(Vector3 vector3, long seed) {
    return noise(seed, vector3.getX(), vector3.getY(), vector3.getZ());
  }
  
  default double noise(Vector3Int vector3, long seed) {
    return noise(seed, vector3.getX(), vector3.getY(), vector3.getZ());
  }
  
  
  default double noise(Vector2 vector2, long seed) {
    return noise(seed, vector2.getX(), vector2.getZ());
  }
  
  default double noise(Vector2Int vector2, long seed) {
    return noise(seed, vector2.getX(), vector2.getZ());
  }
  
  double noise(long seed, double x, double y);
  
  default double noise(long seed, int x, int y) {
    return noise(seed, (double) x, y);
  }
  
  double noise(long seed, double x, double y, double z);
  
  default double noise(long seed, int x, int y, int z) {
    return noise(seed, (double) x, y, z);
  }
  
  /**
   * The most that the noise changes from one block to the next. Infinite when it is not known, or when it jumps.
   */
  default double maxSlope() {
    return Double.POSITIVE_INFINITY;
  }
  
  /**
   * Whether the noise has the same value at all heights between two of the same column. Only true when that is certain.
   *
   * @param first  value at y0
   * @param second value at y1
   */
  default boolean sameBetween(double y0, double y1, double first, double second) {
    return false;
  }
}
