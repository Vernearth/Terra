/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.world.landscape;

import java.util.List;

import com.dfsek.terra.api.world.WritableWorld;


/**
 * The places that a {@code sites} statement of the world file chose: the land there is flat already when it is generated, for
 * something to be built on it. They depend on the seed of the world only, so everyone knows them before there is a single block.
 */
public interface Sites {
    /**
     * One place.
     *
     * @param x     and z the middle of it
     * @param level the height of the highest block of its ground
     * @param wide  how many blocks of flat ground it has from side to side
     * @param seed  a number of its own, to choose what is built there and how
     */
    record Site(int x, int z, int level, int wide, long seed) {
    }

    /** How many blocks its flat ground has from side to side. */
    int wide();

    /** The ones with their middle in an area, first and last block included, in an order that is always the same. */
    List<Site> between(long seed, int minX, int minZ, int maxX, int maxZ);


    /** Knows what stands on the sites. The plants ask it, so that no tree grows into a wall. */
    interface Builder {
        /** Whether something is built in a column at a height, or no further than some blocks from it. */
        boolean isBuilt(WritableWorld world, int x, int y, int z, int margin);
    }
}
