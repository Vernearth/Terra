/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script.builders;

import com.dfsek.terra.addons.terrascript.parser.lang.*;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.*;
import com.dfsek.terra.addons.terrascript.tokenizer.Position;

import java.util.List;

public class ClampFunctionBuilder implements FunctionBuilder<Function<Number>> {
  
  @Override
  public Function<Number> build(List<Returnable<?>> argumentList, Position position) {
    return new Function<>() {
      @Override
      public ReturnType returnType() {
        return ReturnType.NUMBER;
      }
      
      @Override
      public Number apply(ImplementationArguments implementationArguments, Scope scope) {
        double value = ((Returnable<Number>) argumentList.get(0)).apply(implementationArguments, scope).doubleValue();
        double min = ((Returnable<Number>) argumentList.get(1)).apply(implementationArguments, scope).doubleValue();
        double max = ((Returnable<Number>) argumentList.get(2)).apply(implementationArguments, scope).doubleValue();
        
        return Math.max(min, Math.min(max, value));
      }
      
      @Override
      public Position position() {
        return position;
      }
    };
  }
  
  @Override
  public int argNumber() {
    return 3;
  }
  
  @Override
  public Returnable.ReturnType getArgument(int position) {
    return position >= 0 && position <= 2 ? Returnable.ReturnType.NUMBER : null;
  }
}
