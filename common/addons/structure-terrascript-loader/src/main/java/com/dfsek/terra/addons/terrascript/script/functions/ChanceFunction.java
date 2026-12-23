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


public class ChanceFunction implements Function<Boolean> {
  private final Returnable<Number> percentageReturnable;
  private final Position position;
  
  public ChanceFunction(Returnable<Number> percentageReturnable, Position position) {
    this.percentageReturnable = percentageReturnable;
    this.position = position;
  }
  
  @Override
  public ReturnType returnType() {
    return ReturnType.BOOLEAN;
  }
  
  @Override
  public Boolean apply(ImplementationArguments implementationArguments, Scope scope) {
    double percentage = percentageReturnable.apply(implementationArguments, scope).doubleValue();
    if (percentage <= 0) return false;
    if (percentage >= 100) return true;
    
    percentage = Math.max(0, Math.min(100, percentage));
    
    double randomValue = ((TerraImplementationArguments) implementationArguments).getRandom().nextDouble() * 100;
    
    return randomValue < percentage;
  }
  
  @Override
  public Position position() {
    return position;
  }
}
