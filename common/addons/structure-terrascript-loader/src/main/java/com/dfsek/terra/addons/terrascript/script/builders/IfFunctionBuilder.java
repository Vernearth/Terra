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

public class IfFunctionBuilder implements FunctionBuilder<Function<Object>> {
  
  @Override
  public Function<Object> build(List<Returnable<?>> argumentList, Position position) {
    return new Function<>() {
      @Override
      public ReturnType returnType() {
        return ReturnType.OBJECT;
      }
      
      @Override
      public Object apply(ImplementationArguments implementationArguments, Scope scope) {
        boolean condition = ((Returnable<Boolean>) argumentList.get(0)).apply(implementationArguments, scope);
        Object trueValue = argumentList.get(1).apply(implementationArguments, scope);
        Object falseValue = argumentList.size() > 2 ? argumentList.get(2).apply(implementationArguments, scope) : null;
        
        return condition ? trueValue : falseValue;
      }
      
      @Override
      public Position position() {
        return position;
      }
    };
  }
  
  @Override
  public int argNumber() {
    return 2; // minimum:condition, trueValue
  }
  
  @Override
  public Returnable.ReturnType getArgument(int position) {
    return switch (position) {
      case 0 -> Returnable.ReturnType.BOOLEAN;
      case 1, 2 -> Returnable.ReturnType.OBJECT;
      default -> null;
    };
  }
}
