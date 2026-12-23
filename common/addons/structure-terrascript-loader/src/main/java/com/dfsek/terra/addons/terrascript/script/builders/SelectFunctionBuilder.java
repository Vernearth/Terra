/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script.builders;

import com.dfsek.terra.addons.terrascript.parser.lang.*;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.*;
import com.dfsek.terra.addons.terrascript.script.TerraImplementationArguments;
import com.dfsek.terra.addons.terrascript.tokenizer.Position;

import java.util.*;


public class SelectFunctionBuilder implements FunctionBuilder<Function<Object>> {
  
  @Override
  public Function<Object> build(List<Returnable<?>> argumentList, Position position) {
    return new Function<>() {
      @Override
      public ReturnType returnType() {
        return ReturnType.OBJECT;
      }
      
      @Override
      public Object apply(ImplementationArguments implementationArguments, Scope scope) {
        if (argumentList.isEmpty()) {
          throw new IllegalArgumentException("Select function requires at least one argument");
        }
        
        var random = ((TerraImplementationArguments) implementationArguments).getRandom();
        var selectedIndex = random.nextInt(argumentList.size());
        
        Returnable<?> selectedReturnable = argumentList.get(selectedIndex);
        return selectedReturnable.apply(implementationArguments, scope);
      }
      
      @Override
      public Position position() {
        return position;
      }
    };
  }
  
  @Override
  public int argNumber() {
    return -1;
  }
  
  @Override
  public Returnable.ReturnType getArgument(int position) {
    return Returnable.ReturnType.OBJECT;
  }
}
