/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.paralithic.noise;

import com.dfsek.paralithic.functions.Function;
import com.dfsek.paralithic.lang.Definition;
import com.dfsek.paralithic.node.Statefulness;


/**
 * An expression sampler that another expression calls. It is written into the one that calls it, so what they have in common is
 * calculated once, and what does not change with y once for each column.
 *
 * @param plain the same as a call, for an expression that would get too big
 */
public record ExpressionSource(Definition definition, Function plain) implements Definition.Source {
    @Override
    public int getArgNumber() {
        return definition.parameters().size();
    }

    @Override
    public Statefulness statefulness() {
        return Statefulness.CONTEXTUAL;
    }
}
