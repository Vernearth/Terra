/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.paralithic.noise;

import com.dfsek.paralithic.functions.dynamic.Context;
import com.dfsek.paralithic.functions.dynamic.DynamicFunction;
import com.dfsek.paralithic.node.Statefulness;

import com.dfsek.terra.addons.noise.samplers.noise.ExpressionFunction;
import com.dfsek.terra.api.noise.NoiseSampler;


public class NoiseFunction2 implements DynamicFunction {
    private final NoiseSampler gen;
    private final ExpressionFunction expression;

    public NoiseFunction2(NoiseSampler gen) {
        this.gen = gen;
        this.expression = gen instanceof ExpressionFunction function ? function : null;
    }

    @Override
    public double eval(double... args) {
        throw new UnsupportedOperationException("Cannot evaluate seeded function without seed context.");
    }

    @Override
    public double eval(Context context, double... args) {
        return eval(context, args[0], args[1]);
    }

    /** The one compiled expressions call: without an array for each block. */
    @Override
    public double eval(Context context, double a, double b) {
        SeedContext world = (SeedContext) context;
        return expression != null ? expression.noise(world, a, b) : gen.noise(world.seed(), a, b);
    }

    @Override
    public int getArgNumber() {
        return 2;
    }

    @Override
    public Statefulness statefulness() {
        return Statefulness.CONTEXTUAL;
    }
}
