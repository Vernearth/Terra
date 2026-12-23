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


public class NoiseFunction3 implements DynamicFunction {
    private final NoiseSampler gen;
    private final ExpressionFunction expression;

    public NoiseFunction3(NoiseSampler gen) {
        this.gen = gen;
        this.expression = gen instanceof ExpressionFunction function ? function : null;
    }

    @Override
    public double eval(double... args) {
        throw new UnsupportedOperationException("Cannot evaluate seeded function without seed context.");
    }

    @Override
    public double eval(Context context, double... args) {
        return eval(context, args[0], args[1], args[2]);
    }

    /** The one compiled expressions call: without an array for each block. */
    @Override
    public double eval(Context context, double a, double b, double c) {
        SeedContext world = (SeedContext) context;
        return expression != null ? expression.noise(world, a, b, c) : gen.noise(world.seed(), a, b, c);
    }

    @Override
    public int getArgNumber() {
        return 3;
    }

    @Override
    public Statefulness statefulness() {
        return Statefulness.CONTEXTUAL;
    }
}
