/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script.builders;

import com.dfsek.terra.addons.terrascript.parser.lang.Returnable;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.FunctionBuilder;
import com.dfsek.terra.addons.terrascript.script.functions.RandomIntFunction;
import com.dfsek.terra.addons.terrascript.tokenizer.Position;

import java.util.List;


public class RandomFunctionBuilder implements FunctionBuilder<RandomIntFunction> {
  @Override
  public RandomIntFunction build(List<Returnable<?>> argumentList, Position position) {
    if (argumentList.size() == 1) {
      return new RandomIntFunction((Returnable<Number>) argumentList.get(0), position);
    } else {
      return new RandomIntFunction((Returnable<Number>) argumentList.get(0), (Returnable<Number>) argumentList.get(1), position);
    }
  }
  
  @Override
  public int argNumber() {
    return -1;
  }
  
  @Override
  public Returnable.ReturnType getArgument(int position) {
    if (position == 0 || position == 1) return Returnable.ReturnType.NUMBER;
    return null;
  }
}
