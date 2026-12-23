/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.paralithic.functions.dynamic.Context;
import com.dfsek.paralithic.functions.dynamic.ImplicitFunction;
import com.dfsek.paralithic.node.Statefulness;

import java.util.List;

import com.dfsek.terra.addons.noise.paralithic.noise.SeedContext;


/** Something that a place has. What is not given to it is taken from the place where it is written. */
record PlaceFunction(String written, Stage stage, int given, List<String> implicit, Of of) implements ImplicitFunction, Staged {
    interface Of {
        double at(SeedContext context, double[] args);
    }

    /** Of a column. */
    static PlaceFunction column(String written, Stage stage, Of of) {
        return new PlaceFunction(written, stage, 0, List.of("x", "z"), of);
    }

    @Override
    public double eval(Context context, double... args) {
        return of.at((SeedContext) context, args);
    }

    @Override
    public double eval(double... args) {
        throw new UnsupportedOperationException(written + " needs a world.");
    }

    @Override
    public int getArgNumber() {
        return given + implicit.size();
    }

    @Override
    public Statefulness statefulness() {
        return Statefulness.CONTEXTUAL;
    }
}
