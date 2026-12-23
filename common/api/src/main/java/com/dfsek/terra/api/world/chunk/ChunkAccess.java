/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.world.chunk;

import com.dfsek.terra.api.Handle;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.postgen.*;
import org.jetbrains.annotations.NotNull;


public interface ChunkAccess extends Handle {
  
  /**
   * Set the block at x,y,z in the chunk data to material.
   * <p>
   * Setting blocks outside the chunk's bounds does nothing.
   *
   * @param x       the x location in the chunk from 0-15 inclusive
   * @param y       the y location in the chunk from 0 (inclusive) - maxHeight (exclusive)
   * @param z       the z location in the chunk from 0-15 inclusive
   * @param data    the type to set the block to
   * @param physics whether to calculate physics
   */
  void setBlock(int x, int y, int z, BlockState data, boolean physics);
  
  /**
   * Set the block at x,y,z in the chunk data to material.
   * <p>
   * Setting blocks outside the chunk's bounds does nothing.
   *
   * @param x          the x location in the chunk from 0-15 inclusive
   * @param y          the y location in the chunk from 0 (inclusive) - maxHeight (exclusive)
   * @param z          the z location in the chunk from 0-15 inclusive
   * @param blockState the type to set the block to
   */
  default void setBlock(int x, int y, int z, @NotNull BlockState blockState) {
    setBlock(x, y, z, blockState, false);
  }
  
  /**
   * Get the type and data of the block at x, y, z.
   * <p>
   * Getting blocks outside the chunk's bounds returns air.
   *
   * @param x the x location in the chunk from 0-15 inclusive
   * @param y the y location in the chunk from 0 (inclusive) - maxHeight (exclusive)
   * @param z the z location in the chunk from 0-15 inclusive
   * @return the data of the block or the BlockData for air if x, y or z are outside the chunk's bounds
   */
  @NotNull BlockState getBlock(int x, int y, int z);
  
  /**
   * Gets the minimum height of the chunk.
   *
   * @return the minimum height of the chunk
   */
  int getMinHeight();
  
  /**
   * Gets the maximum height of the chunk.
   *
   * @return the maximum height of the chunk
   */
  int getMaxHeight();
  
  /**
   * Adds a postgen callback to the chunk.
   *
   * @param globalX the global x coordinate of the chunk
   * @param globalZ the global z coordinate of the chunk
   * @param callback the postgen callback to add
   */
  void addPostgenCallback(int globalX, int globalZ, PostgenCallback callback);
  
  /**
   * Schedules a block to be set after the chunk is generated.
   *
   * @param x the x location in the chunk from 0-15 inclusive
   * @param y the y location in the chunk from 0 (inclusive) - maxHeight (exclusive)
   * @param z the z location in the chunk from 0-15 inclusive
   * @param state the type to set the block to
   * @param physics whether to calculate physics
   */
  default void scheduleBlock(int x, int y, int z, BlockState state, boolean physics) {
    addPostgenCallback(x, z, new ScheduledBlockPostgenCallback(x, y, z, state, physics));
  }
  
  /**
   * Checks if the block at x,y,z is accessible.
   *
   * @param x the x location in the chunk from 0-15 inclusive
   * @param y the y location in the chunk from 0 (inclusive) - maxHeight (exclusive)
   * @param z the z location in the chunk from 0-15 inclusive
   * @return true if the block is accessible, false otherwise
   */
  default boolean isAccessible(int x, int y, int z) {
    return true;
  }
  
  /**
   * Sets the block at x,y,z in the chunk data to material or schedules it to be set after the chunk is generated.
   *
   * @param x       the x location in the chunk from 0-15 inclusive
   * @param y       the y location in the chunk from 0 (inclusive) - maxHeight (exclusive)
   * @param z       the z location in the chunk from 0-15 inclusive
   * @param data    the type to set the block to
   * @param physics whether to calculate physics
   */
  default boolean setOrScheduleBlock(int x, int y, int z, BlockState data, boolean physics) {
    if (isAccessible(x, y, z)) {
      setBlock(x, y, z, data, physics);
      return true;
    } else {
      scheduleBlock(x, y, z, data, physics);
      return false;
    }
  }
}
