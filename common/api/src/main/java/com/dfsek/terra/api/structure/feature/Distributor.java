/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.structure.feature;

import com.dfsek.terra.api.world.WritableWorld;

/**
 * Distributors are used to determine if a feature should be generated at a given location.
 */
public interface Distributor {
  
  /**
   * Always returns true.
   */
  static Distributor yes() {
    return (x, z, seed) -> true;
  }
  
  /**
   * Always returns false.
   */
  static Distributor no() {
    return (x, z, seed) -> false;
  }
  
  /**
   * Returns true if the distributor matches the given location.
   */
  boolean matches(int x, int z, long seed);
  
  /**
   * Returns true if the distributor matches the given location.
   */
  default boolean matches(WritableWorld world, int x, int z, long seed) {
    return matches(x, z, seed);
  }
  
  default Distributor and(Distributor other) {
    return (x, z, seed) -> this.matches(x, z, seed) && other.matches(x, z, seed);
  }
  
  default Distributor or(Distributor other) {
    return (x, z, seed) -> this.matches(x, z, seed) || other.matches(x, z, seed);
  }
  
  default Distributor xor(Distributor other) {
    return (x, z, seed) -> this.matches(x, z, seed) ^ other.matches(x, z, seed);
  }
}
