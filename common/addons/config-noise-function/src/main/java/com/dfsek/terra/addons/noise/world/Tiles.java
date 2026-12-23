/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import java.util.concurrent.atomic.AtomicReferenceArray;


/**
 * Squares of something calculated once for all the threads that ask for it, with a place for each and no locks. Two threads that
 * want the same square at once can both make it: they are equal, and one of them stays.
 */
final class Tiles<T> {
    private record Tile<T>(long seed, int x, int z, T value) {
    }


    interface Maker<T> {
        T make(long seed, int x, int z);
    }

    private final int side, bits;
    private final AtomicReferenceArray<Tile<T>> tiles;
    private final Maker<T> maker;

    /** @param bits how many squares to a side it keeps, as a power of 2 */
    Tiles(int bits, Maker<T> maker) {
        this.bits = bits;
        this.side = (1 << bits) - 1;
        this.tiles = new AtomicReferenceArray<>(1 << bits * 2);
        this.maker = maker;
    }

    T get(long seed, int x, int z) {
        int at = x & side | (z & side) << bits;
        Tile<T> tile = tiles.getAcquire(at);
        if(tile != null && tile.x == x && tile.z == z && tile.seed == seed) return tile.value;
        T made = maker.make(seed, x, z);
        tiles.setRelease(at, new Tile<>(seed, x, z, made));
        return made;
    }
}
