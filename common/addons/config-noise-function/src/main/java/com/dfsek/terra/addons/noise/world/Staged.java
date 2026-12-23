/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.paralithic.functions.dynamic.DynamicFunction;


/** A function that needs something the world has only after some step of its generation. */
public interface Staged extends DynamicFunction {
    /** In the order they happen. What belongs to one can use the ones before it. */
    enum Stage {
        /** Only the place: it can decide the biomes. */
        LAND("the place"),
        /** Needs the biomes: it can shape the land. */
        BIOMES("the biomes"),
        /** Needs the shape of the land: it can choose blocks and plants. */
        RELIEF("the shape of the land"),
        /** Needs the blocks in the world. */
        BLOCKS("the blocks that are already there");

        final String needs;

        Stage(String needs) {
            this.needs = needs;
        }
    }

    Stage stage();

    /** How it is written in an expression. */
    String written();
}
