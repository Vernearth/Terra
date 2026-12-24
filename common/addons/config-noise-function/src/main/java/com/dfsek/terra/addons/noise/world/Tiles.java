/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.terra.api.util.cache.Once;

import java.util.concurrent.atomic.AtomicReferenceArray;


/**
 * Squares of something calculated once for all the threads that ask for it, with a place for each and no locks. Two threads that
 * want the same square at once can both make it: they are equal, and one of them stays.
 */
final class Tiles<T> {
    private static final class Tile<T> extends Once<T> {
        private final long seed;
        private final int x, z;

        private Tile(long seed, int x, int z) {
            this.seed = seed;
            this.x = x;
            this.z = z;
        }

        private boolean is(long seed, int x, int z) {
            return this.x == x && this.z == z && this.seed == seed;
        }
    }


    interface Maker<T> {
        T make(long seed, int x, int z);
    }

    /** What to multiply z by, for each number of bits, so that the nearest two squares in one place are as far apart as they can be. */
    private static final int[] TURN = { 19, 23, 71, 67, 271, 47, 671, 1307 };
    private final int mask, turn;
    private final AtomicReferenceArray<Tile<T>> tiles;
    private final Maker<T> maker;

    /**
     * @param bits how many squares it keeps, as a power of 2 from 6 to 13. A player who flies needs a strip as wide as what they see, and
     *             a few squares long: 11 keeps apart what is up to 47 squares away in any direction, 12 up to 67.
     */
    Tiles(int bits, Maker<T> maker) {
        this.mask = (1 << bits) - 1;
        this.turn = TURN[bits - 6];
        this.tiles = new AtomicReferenceArray<>(1 << bits);
        this.maker = maker;
    }

    T get(long seed, int x, int z) {
        int at = x + z * turn & mask;
        Tile<T> tile = tiles.getAcquire(at);
        if(tile == null || !tile.is(seed, x, z)) {
            Tile<T> mine = new Tile<>(seed, x, z), now = tiles.compareAndExchange(at, tile, mine);
            // Another thread may have come first with the same one
            tile = now != tile && now != null && now.is(seed, x, z) ? now : mine;
        }
        T known = tile.known();
        return known != null ? known : tile.get(() -> maker.make(seed, x, z));
    }
}
