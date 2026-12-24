/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.normalizer;

import com.dfsek.paralithic.eval.tokenizer.ParseException;
import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.addons.noise.config.DimensionApplicableNoiseSampler;
import com.dfsek.terra.addons.noise.config.templates.FunctionTemplate;
import com.dfsek.terra.addons.noise.normalizer.ExpressionNormalizer;
import com.dfsek.terra.addons.noise.paralithic.ExpressionEnvironment;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.*;

import static com.dfsek.terra.addons.noise.paralithic.FunctionUtil.convertFunctionsAndSamplers;


@SuppressWarnings({"unused", "FieldMayBeFinal"})
public class ExpressionNormalizerTemplate extends NormalizerTemplate<ExpressionNormalizer> {
  
  private final Map<String, DimensionApplicableNoiseSampler> globalSamplers;
  private final Map<String, FunctionTemplate> globalFunctions;
  private final ExpressionEnvironment environment;
  
  @Value("expression")
  private @Meta String expression;
  
  @Value("variables")
  @Default
  private @Meta Map<String, @Meta Double> vars = new Object2ObjectOpenHashMap<>();
  
  @Value("samplers")
  @Default
  private @Meta LinkedHashMap<String, @Meta DimensionApplicableNoiseSampler> samplers = new LinkedHashMap<>(); // java.util: the loader goes by this class
  
  @Value("functions")
  @Default
  private @Meta LinkedHashMap<String, @Meta FunctionTemplate> functions = new LinkedHashMap<>(); // java.util: the loader goes by this class
  
  public ExpressionNormalizerTemplate(Map<String, DimensionApplicableNoiseSampler> globalSamplers,
                                      Map<String, FunctionTemplate> globalFunctions,
                                      ExpressionEnvironment environment) {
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
      return new ExpressionNormalizer(function, convertFunctionsAndSamplers(mergedFunctions, mergedSamplers, environment), expression, vars, environment);
    } catch (ParseException e) {
      throw new RuntimeException(ExpressionEnvironment.explain("The expression", expression, e), e);
    }
  }
}
