/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.structure;

import com.dfsek.terra.api.util.Rotation;
import com.dfsek.terra.api.util.vector.Vector3Int;
import com.dfsek.terra.api.world.WritableWorld;
import org.jetbrains.annotations.NotNull;

import java.util.Random;

/**
 * Structure interface.
 */
public interface Structure {
  
  /**
   * Generates the structure at the given position.
   *
   * @param posX     The x coordinate of the position to generate the structure at.
   * @param posY     The y coordinate of the position to generate the structure at.
   * @param posZ     The z coordinate of the position to generate the structure at.
   * @param world    The world to generate the structure in.
   * @param random   The random to use for generation.
   * @param rotation The rotation to use for generation.
   * @param chunkX   The x coordinate of the chunk to generate the structure in.
   * @param chunkZ   The z coordinate of the chunk to generate the structure in.
   * @return True if the structure was generated successfully, false otherwise.
   */
  default boolean generate(int posX, int posY, int posZ, @NotNull WritableWorld world, @NotNull Random random, @NotNull Rotation rotation, int chunkX, int chunkZ) {
    return generate(Vector3Int.of(posX, posY, posZ), world, random, rotation);
  }
  
  /**
   * Generates the structure at the given position.
   *
   * @param pos The position to generate the structure at.
   * @param world The world to generate the structure in.
   * @param random The random to use for generation.
   * @param rotation The rotation to use for generation.
   * @return True if the structure was generated successfully, false otherwise.
   */
  default boolean generate(Vector3Int pos, WritableWorld world, Random random, Rotation rotation) {
    return false;
  }
}
