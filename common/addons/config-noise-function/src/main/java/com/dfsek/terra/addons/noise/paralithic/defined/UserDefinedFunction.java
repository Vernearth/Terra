/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.paralithic.defined;

import com.dfsek.paralithic.eval.parser.Parser;
import com.dfsek.paralithic.eval.parser.Scope;
import com.dfsek.paralithic.eval.tokenizer.ParseException;
import com.dfsek.paralithic.functions.Function;
import com.dfsek.paralithic.lang.Definition;
import com.dfsek.paralithic.node.Statefulness;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.Map;
import java.util.Map.Entry;

import com.dfsek.terra.addons.noise.config.templates.FunctionTemplate;
import com.dfsek.terra.addons.noise.paralithic.ExpressionEnvironment;


/** A function of a pack. It is written into the expressions that call it, so what they have in common is calculated once. */
public class UserDefinedFunction implements Definition.Source {
    private final Definition definition;

    protected UserDefinedFunction(Definition definition) {
        this.definition = definition;
    }

    public static UserDefinedFunction newInstance(FunctionTemplate template, ExpressionEnvironment environment, Map<String, Double> constants)
    throws ParseException {
        Map<String, Function> nested = new Object2ObjectOpenHashMap<>();
        for(Entry<String, FunctionTemplate> entry : template.getFunctions().entrySet()) {
            nested.put(entry.getKey(), environment.defined(entry.getValue()));
        }
        Parser parser = environment.parser(nested);
        Scope scope = new Scope();
        constants.forEach(scope::create);
        return new UserDefinedFunction(parser.define(template.getFunction(), template.getArgs(), scope));
    }

    @Override
    public Definition definition() {
        return definition;
    }

    @Override
    public int getArgNumber() {
        return definition.parameters().size();
    }

    @Override
    public Statefulness statefulness() {
        return Statefulness.STATELESS;
    }
}
