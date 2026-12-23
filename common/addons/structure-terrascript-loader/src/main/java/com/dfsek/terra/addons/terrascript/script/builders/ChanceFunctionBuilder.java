/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script.builders;

import com.dfsek.terra.addons.terrascript.parser.lang.Returnable;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.FunctionBuilder;
import com.dfsek.terra.addons.terrascript.script.functions.ChanceFunction;
import com.dfsek.terra.addons.terrascript.tokenizer.Position;

import java.util.List;


public class ChanceFunctionBuilder implements FunctionBuilder<ChanceFunction> {
  @Override
  public ChanceFunction build(List<Returnable<?>> argumentList, Position position) {
    return new ChanceFunction((Returnable<Number>) argumentList.get(0), position);
  }
  
  @Override
  public int argNumber() {
    return 1;
  }
  
  @Override
  public Returnable.ReturnType getArgument(int position) {
    if (position == 0) return Returnable.ReturnType.NUMBER;
    return null;
  }
}
