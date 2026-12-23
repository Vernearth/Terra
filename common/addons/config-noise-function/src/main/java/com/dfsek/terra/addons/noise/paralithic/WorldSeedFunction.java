/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.paralithic;

import com.dfsek.paralithic.functions.dynamic.Context;
import com.dfsek.paralithic.functions.dynamic.DynamicFunction;
import com.dfsek.paralithic.functions.dynamic.KeyedContext;
import com.dfsek.paralithic.node.Statefulness;


/** worldSeed(): the seed of the world, from 0 to 1 million so that arithmetic with it keeps its precision. */
class WorldSeedFunction implements DynamicFunction {
    @Override
    public double eval(double... args) {
        return 0;
    }

    @Override
    public double eval(Context context, double... args) {
        return context instanceof KeyedContext keyed ? Math.floorMod(keyed.key(), 1_000_000L) : 0;
    }

    @Override
    public int getArgNumber() {
        return 0;
    }

    @Override
    public Statefulness statefulness() {
        return Statefulness.CONTEXTUAL;
    }
}
