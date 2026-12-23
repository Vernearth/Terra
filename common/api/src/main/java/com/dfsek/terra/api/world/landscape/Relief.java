/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.world.landscape;

/** The shape of the land as it is calculated, before caves and whatever is built on it: the same whatever was generated first. */
public interface Relief {
    /** Where there is no water. */
    int DRY = -1000;

    /** The height of the highest block of the ground in each column of a chunk, x * 16 + z, or the bottom of the world. */
    int[] surfaces(long seed, int chunkX, int chunkZ);

    /** The height of the highest block of water in each column of a chunk, x * 16 + z, or {@link #DRY}. */
    default int[] waters(long seed, int chunkX, int chunkZ) {
        return waters(seed, chunkX, chunkZ, surfaces(seed, chunkX, chunkZ));
    }

    /** The same for who already has the {@link #surfaces} of the chunk, which take the longest to know. They are not changed. */
    int[] waters(long seed, int chunkX, int chunkZ, int[] surfaces);

    /**
     * The height of the water that the pack put in a column, in eighths of a block, or {@link #DRY}. 8 * 70 is a full block at 70, and
     * 8 * 70 - 3 one at 70 that is 3 layers lower. The sea is not counted.
     */
    default int layers(long seed, int x, int z) {
        return DRY;
    }

    /** Whether a place is inside of a tunnel of the pack, with rock over it. */
    default boolean isTunnel(long seed, int x, int y, int z) {
        return false;
    }
}
