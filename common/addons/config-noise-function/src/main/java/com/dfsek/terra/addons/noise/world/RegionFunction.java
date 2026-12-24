/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.paralithic.lang.RegionProgram;
import com.dfsek.terra.api.util.cache.Once;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.util.concurrent.atomic.AtomicLong;

import com.dfsek.terra.addons.noise.paralithic.noise.SeedContext;


/** {@code region name 512 step 4 { ... }}: squares calculated whole, by one thread while the others wait for them. */
final class RegionFunction extends MapFunction {
    /** Cells of all the squares that are kept: 64 MB. */
    private static final long KEPT = 8_000_000;

    private record Square(long seed, int x, int z) {
    }

    private final RegionProgram program;
    private final int size, step, side;
    private final Cache<Square, Once<double[]>> squares;
    private final AtomicLong slowest = new AtomicLong();

    RegionFunction(String name, Stage stage, RegionProgram program, int size, int step) {
        super(name, stage);
        this.program = program;
        this.size = size;
        this.step = step;
        this.side = program.side();
        // The four squares around a corner always fit, or they would push each other out
        this.squares = Caffeine.newBuilder().maximumSize(Math.max(KEPT / ((long) side * side), 5)).build();
    }

    @Override
    double at(long seed, double x, double z) {
        int rx = (int) Math.floor(x / size), rz = (int) Math.floor(z / size);
        double gx = (x - (double) rx * size) / step, gz = (z - (double) rz * size) / step;
        int i = Math.min((int) gx, side - 2), j = Math.min((int) gz, side - 2);
        double fx = gx - i, fz = gz - j;
        double[] cells = square(new Square(seed, rx, rz));
        int at = i * side + j;
        double near = fz == 0 ? cells[at] : cells[at] * (1 - fz) + cells[at + 1] * fz;
        if(fx == 0) return near;
        double far = fz == 0 ? cells[at + side] : cells[at + side] * (1 - fz) + cells[at + side + 1] * fz;
        return near * (1 - fx) + far * fx;
    }

    private double[] square(Square square) {
        return squares.get(square, s -> new Once<>()).get(() -> make(square));
    }

    private double[] make(Square square) {
        long start = System.nanoTime();
        double[] cells = program.run(SeedContext.of(square.seed), (double) square.x * size, (double) square.z * size);
        slowest.accumulateAndGet(System.nanoTime() - start, Math::max);
        return cells;
    }

    /** What the slowest square so far took. */
    double millis() {
        return slowest.get() / 1e6;
    }
}
