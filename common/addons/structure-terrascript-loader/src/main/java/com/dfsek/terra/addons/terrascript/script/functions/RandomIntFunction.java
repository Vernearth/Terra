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


public class RandomIntFunction implements Function<Integer> {
  private final Returnable<Number> minReturnable;
  private final Returnable<Number> maxReturnable;
  private final Position position;
  
  public RandomIntFunction(Returnable<Number> maxReturnable, Position position) {
    this.minReturnable = null;
    this.maxReturnable = maxReturnable;
    this.position = position;
  }
  
  public RandomIntFunction(Returnable<Number> minReturnable, Returnable<Number> maxReturnable, Position position) {
    this.minReturnable = minReturnable;
    this.maxReturnable = maxReturnable;
    this.position = position;
  }
  
  
  @Override
  public ReturnType returnType() {
    return ReturnType.NUMBER;
  }
  
  @Override
  public Integer apply(ImplementationArguments implementationArguments, Scope scope) {
    int max = maxReturnable.apply(implementationArguments, scope).intValue();
    
    if (minReturnable == null) {
      return ((TerraImplementationArguments) implementationArguments).getRandom().nextInt(max);
    } else {
      int min = minReturnable.apply(implementationArguments, scope).intValue();
      int range = max - min;
      return min + ((TerraImplementationArguments) implementationArguments).getRandom().nextInt(range);
    }
  }
  
  @Override
  public Position position() {
    return position;
  }
}
