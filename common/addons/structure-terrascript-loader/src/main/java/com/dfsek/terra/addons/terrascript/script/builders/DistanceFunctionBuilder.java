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

public class DistanceFunctionBuilder implements FunctionBuilder<Function<Number>> {
  
  @Override
  public Function<Number> build(List<Returnable<?>> argumentList, Position position) {
    return new Function<>() {
      @Override
      public ReturnType returnType() {
        return ReturnType.NUMBER;
      }
      
      @Override
      public Number apply(ImplementationArguments implementationArguments, Scope scope) {
        double x1 = ((Returnable<Number>) argumentList.get(0)).apply(implementationArguments, scope).doubleValue();
        double y1 = ((Returnable<Number>) argumentList.get(1)).apply(implementationArguments, scope).doubleValue();
        double z1 = ((Returnable<Number>) argumentList.get(2)).apply(implementationArguments, scope).doubleValue();
        double x2 = ((Returnable<Number>) argumentList.get(3)).apply(implementationArguments, scope).doubleValue();
        double y2 = ((Returnable<Number>) argumentList.get(4)).apply(implementationArguments, scope).doubleValue();
        double z2 = ((Returnable<Number>) argumentList.get(5)).apply(implementationArguments, scope).doubleValue();
        
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dz = z2 - z1;
        
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
      }
      
      @Override
      public Position position() {
        return position;
      }
    };
  }
  
  @Override
  public int argNumber() {
    return 6;
  }
  
  @Override
  public Returnable.ReturnType getArgument(int position) {
    return position >= 0 && position <= 5 ? Returnable.ReturnType.NUMBER : null;
  }
}
