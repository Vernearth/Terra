/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.paralithic.noise;

import com.dfsek.paralithic.functions.dynamic.KeyedContext;


/** The world an expression is calculated in. */
public class SeedContext implements KeyedContext {
    private final long seed, world;

    /** The last one that somebody asked for: mostly there is one world, and millions of questions about it. */
    private static SeedContext last = new SeedContext(0);

    public static SeedContext of(long seed) {
        SeedContext known = last;
        return known.seed == seed && known.world == seed ? known : (last = new SeedContext(seed));
    }

    public SeedContext(long seed) {
        this(seed, seed);
    }

    /**
     * @param seed  the one of the noise, with the salt of the sampler
     * @param world the one of the world, for what is the same in every sampler
     */
    public SeedContext(long seed, long world) {
        this.seed = seed;
        this.world = world;
    }

    public final long seed() {
        return seed;
    }

    public final long world() {
        return world;
    }

    @Override
    public final long key() {
        return seed;
    }
}
