/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.paralithic.functions.dynamic.Context;
import com.dfsek.paralithic.functions.dynamic.ImplicitFunction;
import com.dfsek.paralithic.lang.CompiledExpression;
import com.dfsek.paralithic.node.Statefulness;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Arrays;
import java.util.List;

import com.dfsek.terra.addons.noise.paralithic.noise.SeedContext;


/** A value of each column that is calculated once and kept for everything that asks for it. */
abstract class MapFunction implements ImplicitFunction, Staged {
    private static final List<String> PLACE = List.of("x", "z");
    private final String name;
    private final Stage stage;

    MapFunction(String name, Stage stage) {
        this.name = name;
        this.stage = stage;
    }

    abstract double at(long seed, double x, double z);

    @Override
    public final double eval(Context context, double x, double z) {
        return at(((SeedContext) context).world(), x, z);
    }

    @Override
    public final double eval(Context context, double... args) {
        return eval(context, args[0], args[1]);
    }

    @Override
    public final double eval(double... args) {
        throw new UnsupportedOperationException(name + " needs the seed of a world.");
    }

    @Override
    public final List<String> implicit() {
        return PLACE;
    }

    @Override
    public final int getArgNumber() {
        return 2;
    }

    @Override
    public final Statefulness statefulness() {
        return Statefulness.CONTEXTUAL;
    }

    @Override
    public final Stage stage() {
        return stage;
    }

    @Override
    public final String written() {
        return name;
    }

    /** {@code map name every 1 = ...} */
    static final class Columns extends MapFunction {
        private static final VarHandle VALUES = MethodHandles.arrayElementVarHandle(double[].class);

        private final CompiledExpression value;
        private final int every;
        private final Tiles<double[]> tiles = new Tiles<>(5, (seed, x, z) -> {
            double[] values = new double[256];
            Arrays.fill(values, Double.NaN);
            return values;
        });

        Columns(String name, Stage stage, CompiledExpression value, int every) {
            super(name, stage);
            this.value = value;
            this.every = every;
        }

        @Override
        double at(long seed, double x, double z) {
            if(every == 1) {
                int bx = (int) x, bz = (int) z;
                return bx == x && bz == z ? kept(seed, bx, bz) : value.evaluate(new SeedContext(seed), x, z);
            }
            double gx = x / every, gz = z / every;
            int x0 = (int) Math.floor(gx), z0 = (int) Math.floor(gz);
            double fx = gx - x0, fz = gz - z0;
            double near = fz == 0 ? kept(seed, x0, z0) : kept(seed, x0, z0) * (1 - fz) + kept(seed, x0, z0 + 1) * fz;
            if(fx == 0) return near;
            double far = fz == 0 ? kept(seed, x0 + 1, z0) : kept(seed, x0 + 1, z0) * (1 - fz) + kept(seed, x0 + 1, z0 + 1) * fz;
            return near * (1 - fx) + far * fx;
        }

        private double kept(long seed, int x, int z) {
            double[] tile = tiles.get(seed, x >> 4, z >> 4);
            int at = (x & 15) << 4 | z & 15;
            double known = (double) VALUES.getOpaque(tile, at);
            if(known != known) VALUES.setOpaque(tile, at, known = value.evaluate(new SeedContext(seed), (double) x * every, (double) z * every));
            return known;
        }
    }
}
