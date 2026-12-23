/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script.builders;

import com.dfsek.terra.addons.terrascript.parser.lang.Returnable;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.FunctionBuilder;
import com.dfsek.terra.addons.terrascript.script.functions.ItemFrameFunction;
import com.dfsek.terra.addons.terrascript.tokenizer.Position;
import com.dfsek.terra.api.Platform;

import java.util.List;

public class ItemFrameFunctionBuilder implements FunctionBuilder<ItemFrameFunction> {
  private final Platform platform;
  
  public ItemFrameFunctionBuilder(Platform platform) {
    this.platform = platform;
  }
  
  @Override
  public ItemFrameFunction build(List<Returnable<?>> argumentList, Position position) {
    return new ItemFrameFunction(
      (Returnable<Number>) argumentList.get(0),
      (Returnable<Number>) argumentList.get(1),
      (Returnable<Number>) argumentList.get(2),
      (Returnable<String>) argumentList.get(3),
      (Returnable<Number>) argumentList.get(4),
      platform,
      position
    );
  }
  
  @Override
  public int argNumber() {
    return 5;
  }
  
  @Override
  public Returnable.ReturnType getArgument(int position) {
    return switch (position) {
      case 0, 1, 2, 4 -> Returnable.ReturnType.NUMBER;
      case 3 -> Returnable.ReturnType.STRING;
      default -> null;
    };
  }
}
