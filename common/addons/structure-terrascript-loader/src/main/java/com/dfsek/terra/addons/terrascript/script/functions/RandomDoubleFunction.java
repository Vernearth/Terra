/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script.functions;

import com.dfsek.terra.addons.terrascript.parser.lang.*;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.Function;
import com.dfsek.terra.addons.terrascript.script.TerraImplementationArguments;
import com.dfsek.terra.addons.terrascript.tokenizer.Position;


public class RandomDoubleFunction implements Function<Double> {
  private final Returnable<Number> minReturnable;
  private final Returnable<Number> maxReturnable;
  private final Position position;
  
  public RandomDoubleFunction(Returnable<Number> maxReturnable, Position position) {
    this.minReturnable = null;
    this.maxReturnable = maxReturnable;
    this.position = position;
  }
  
  public RandomDoubleFunction(Returnable<Number> minReturnable, Returnable<Number> maxReturnable, Position position) {
    this.minReturnable = minReturnable;
    this.maxReturnable = maxReturnable;
    this.position = position;
  }
  
  
  @Override
  public ReturnType returnType() {
    return ReturnType.NUMBER;
  }
  
  @Override
  public Double apply(ImplementationArguments implementationArguments, Scope scope) {
    double max = maxReturnable.apply(implementationArguments, scope).doubleValue();
    
    if (minReturnable == null) {
      return ((TerraImplementationArguments) implementationArguments).getRandom().nextDouble() * max;
    } else {
      double min = minReturnable.apply(implementationArguments, scope).doubleValue();
      double range = max - min;
      return min + (((TerraImplementationArguments) implementationArguments).getRandom().nextDouble() * range);
    }
  }
  
  @Override
  public Position position() {
    return position;
  }
}
