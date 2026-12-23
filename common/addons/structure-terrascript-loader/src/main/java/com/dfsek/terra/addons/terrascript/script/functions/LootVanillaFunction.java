/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script.functions;

import com.dfsek.terra.addons.terrascript.parser.lang.*;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.Function;
import com.dfsek.terra.addons.terrascript.script.*;
import com.dfsek.terra.addons.terrascript.tokenizer.Position;
import com.dfsek.terra.api.util.RotationUtil;
import com.dfsek.terra.api.util.vector.*;
import org.slf4j.*;


public class LootVanillaFunction implements Function<Void> {
  private static final Logger LOGGER = LoggerFactory.getLogger(LootVanillaFunction.class);
  private final Returnable<String> data;
  private final Returnable<Number> x, y, z;
  private final Position position;
  
  public LootVanillaFunction(Returnable<Number> x, Returnable<Number> y, Returnable<Number> z, Returnable<String> data, Position position) {
    this.position = position;
    this.data = data;
    this.x = x;
    this.y = y;
    this.z = z;
  }
  
  @Override
  public Void apply(ImplementationArguments implementationArguments, Scope scope) {
    var arguments = (TerraImplementationArguments) implementationArguments;
    var xz = RotationUtil.rotateVector(Vector2.of(x.apply(implementationArguments, scope).doubleValue(), z.apply(implementationArguments, scope).doubleValue()), arguments.getRotation());
    var apply = Vector3.of((int) Math.round(xz.getX()), y.apply(implementationArguments, scope).intValue(), (int) Math.round(xz.getZ())).mutable().add(arguments.getOrigin()).immutable();
    
    try {
      arguments.getWorld().lootTableVanilla(apply.getBlockX(), apply.getBlockY(), apply.getBlockZ(), data.apply(implementationArguments, scope));
    } catch (Exception e) {
      LOGGER.error("Could not apply vanilla loot at {}", apply, e);
      e.printStackTrace();
    }
    
    return null;
  }
  
  @Override
  public Position position() {
    return position;
  }
  
  @Override
  public ReturnType returnType() {
    return ReturnType.VOID;
  }
}
