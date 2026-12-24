/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.samplers.noise;

import com.dfsek.paralithic.functions.Function;
import com.dfsek.paralithic.lang.CompiledExpression;
import com.dfsek.terra.addons.noise.paralithic.noise.SeedContext;
import com.dfsek.terra.api.noise.InspectableSampler;
import com.dfsek.terra.api.noise.NoiseSampler;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import java.util.Map;


/**
 * NoiseSampler implementation using a Paralithic expression.
 */
public class ExpressionFunction extends NoiseFunction implements InspectableSampler {
  /** What an expression was made of. */
  public record Text(String expression, Map<String, Function> functions, Map<String, Double> variables) {
  }
  
  private final Text text;
  private final CompiledExpression whole;
  private final CompiledExpression expression;
  /** The last context: it never changes, so any thread can use the one of another. */
  private SeedContext last = new SeedContext(0);
  
  /** @param output the part of it this sampler is, or null for its result */
  public ExpressionFunction(CompiledExpression whole, String output, Text text) {
    this.text = output == null ? text : null;
    this.whole = whole;
    this.expression = output == null ? whole : whole.output(output);
    frequency = 1;
  }
  
  private ExpressionFunction(CompiledExpression whole, CompiledExpression part) {
    this.text = null;
    this.whole = whole;
    this.expression = part;
    frequency = 1;
  }
  
  /** What it was made of, to write it into another, or null when it is only a part or has a salt. */
  public Text text() {
    return salt == 0 ? text : null;
  }
  
  private SeedContext context(long seed, long world) {
    SeedContext known = last;
    return known.seed() == seed && known.world() == world ? known : (last = new SeedContext(seed, world));
  }

  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    return expression.evaluate(context(seed, seed - salt), x, 0, y);
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    return expression.evaluate(context(seed, seed - salt), x, y, z);
  }
  
  /** From another expression, that knows the world whatever its salt is. */
  public double noise(SeedContext from, double x, double z) {
    return expression.evaluate(context(from.seed() + salt, from.world()), x, 0, z);
  }
  
  public double noise(SeedContext from, double x, double y, double z) {
    return expression.evaluate(context(from.seed() + salt, from.world()), x, y, z);
  }
  
  @Override
  public Map<String, Double> inspect(long seed, double x, double y, double z) {
    return whole.inspect(new SeedContext(seed + salt, seed), x, y, z);
  }
  
  @Override
  public List<String> parts() {
    return new ObjectArrayList<>(whole.variables());
  }
  
  @Override
  public NoiseSampler part(String name) {
    CompiledExpression part = whole.variables().contains(name) ? whole.variable(name) : null;
    return part == null ? null : new ExpressionFunction(whole, part);
  }
  
  @Override
  public Map<String, Double> costs(long seed, double x, double z) {
    double[][] places = new double[16 * 96][];
    for (int i = 0; i < places.length; i++) places[i] = new double[] { x + i / 96 % 4 * 4, i % 96 * 4 - 64, z + i / 384 * 4 };
    return new Object2ObjectLinkedOpenHashMap<>(whole.costs(new SeedContext(seed + salt, seed), places));
  }
}
