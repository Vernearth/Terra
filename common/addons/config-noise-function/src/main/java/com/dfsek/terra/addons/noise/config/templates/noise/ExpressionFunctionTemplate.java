/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.noise;

import com.dfsek.paralithic.eval.tokenizer.ParseException;
import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.config.DimensionApplicableNoiseSampler;
import com.dfsek.terra.addons.noise.config.templates.*;
import com.dfsek.terra.addons.noise.samplers.noise.ExpressionFunction;
import com.dfsek.terra.addons.noise.paralithic.ExpressionEnvironment;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.*;

import static com.dfsek.terra.addons.noise.paralithic.FunctionUtil.convertFunctionsAndSamplers;


@SuppressWarnings({"FieldMayBeFinal", "unused"})
public class ExpressionFunctionTemplate extends SamplerTemplate<ExpressionFunction> {
  
  private final Map<String, DimensionApplicableNoiseSampler> globalSamplers;
  private final Map<String, FunctionTemplate> globalFunctions;
  private final ExpressionEnvironment environment;
  
  @Value("variables")
  @Default
  private @Meta Map<String, @Meta Double> vars = new Object2ObjectOpenHashMap<>();
  
  @Value("expression")
  private @Meta String expression;
  
  /** A part of the expression with out in front of it: with one text a sampler can be its terrain and another its caves. */
  @Value("output")
  @Default
  private @Meta String output = null;
  
  @Value("samplers")
  @Default
  private @Meta LinkedHashMap<String, @Meta DimensionApplicableNoiseSampler> samplers = new LinkedHashMap<>(); // java.util: the loader goes by this class
  
  @Value("functions")
  @Default
  private @Meta LinkedHashMap<String, @Meta FunctionTemplate> functions = new LinkedHashMap<>(); // java.util: the loader goes by this class
  
  public ExpressionFunctionTemplate(Map<String, DimensionApplicableNoiseSampler> globalSamplers, Map<String, FunctionTemplate> globalFunctions, ExpressionEnvironment environment) {
    this.globalSamplers = globalSamplers;
    this.globalFunctions = globalFunctions;
    this.environment = environment;
  }
  
  @Override
  public NoiseSampler get() {
    var mergedFunctions = new Object2ObjectOpenHashMap<>(globalFunctions);
    mergedFunctions.putAll(functions);
    var mergedSamplers = new Object2ObjectOpenHashMap<>(globalSamplers);
    mergedSamplers.putAll(samplers);
    try {
      var converted = convertFunctionsAndSamplers(mergedFunctions, mergedSamplers, environment);
      var compiled = environment.compile(expression, converted, vars, "x", "y", "z");
      if (output != null && !compiled.outputs().contains(output)) {
        throw new IllegalArgumentException("The expression has no output '" + output + "'. " + (compiled.outputs().isEmpty()
            ? "Write one in it, as: out " + output + " = ...;" : "It has " + String.join(", ", compiled.outputs())));
      }
      return new ExpressionFunction(compiled, output, new ExpressionFunction.Text(expression, converted, vars));
    } catch (ParseException e) {
      throw new RuntimeException(ExpressionEnvironment.explain("The expression", expression, e), e);
    }
  }
}
