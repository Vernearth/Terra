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
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.registry.Registry;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.util.*;
import com.dfsek.terra.api.util.vector.Vector2;
import org.slf4j.*;

import java.util.List;


public class StructureFunction implements Function<Boolean> {
  private static final Logger LOGGER = LoggerFactory.getLogger(StructureFunction.class);
  private final Registry<Structure> registry;
  private final Returnable<String> id;
  private final Returnable<Number> x, y, z;
  private final Position position;
  private final Platform platform;
  private final List<Returnable<String>> rotations;
  
  public StructureFunction(Returnable<Number> x, Returnable<Number> y, Returnable<Number> z, Returnable<String> id,
                           List<Returnable<String>> rotations, Registry<Structure> registry, Position position, Platform platform) {
    this.registry = registry;
    this.id = id;
    this.position = position;
    this.x = x;
    this.y = y;
    this.z = z;
    this.platform = platform;
    this.rotations = rotations;
  }
  
  @Override
  public ReturnType returnType() {
    return ReturnType.BOOLEAN;
  }
  
  @Override
  public Boolean apply(ImplementationArguments implementationArguments, Scope scope) {
    TerraImplementationArguments arguments = (TerraImplementationArguments) implementationArguments;
    
    if (arguments.getRecursions() > platform.getTerraConfig().getMaxRecursion())
      throw new RuntimeException("Structure recursion too deep: " + arguments.getRecursions());
    
    Vector2 xz = RotationUtil.rotateVector(Vector2.of(x.apply(implementationArguments, scope).doubleValue(),
      z.apply(implementationArguments, scope).doubleValue()), arguments.getRotation());
    
    
    String app = id.apply(implementationArguments, scope);
    return registry.getByID(app).map(script -> {
      Rotation rotation1;
      String rotString = rotations.get(arguments.getRandom().nextInt(rotations.size())).apply(implementationArguments, scope);
      try {
        rotation1 = Rotation.valueOf(rotString);
      } catch (IllegalArgumentException e) {
        LOGGER.warn("Invalid rotation {}", rotString);
        return false;
      }
      
      if (script instanceof StructureScript structureScript) {
        return structureScript.generate(arguments.getOrigin(),
          arguments.getWorld()
            .buffer((int) Math.round(xz.getX()),
              y.apply(implementationArguments, scope).intValue(),
              (int) Math.round(xz.getZ())),
          arguments.getRandom(),
          arguments.getRotation().rotate(rotation1), arguments.getRecursions() + 1);
      }
      
      var pos = arguments.getOrigin();
      
      return script.generate(pos.getX(), pos.getY(), pos.getZ(),
        arguments.getWorld().buffer((int) Math.round(xz.getX()), y.apply(implementationArguments, scope).intValue(), (int) Math.round(xz.getZ())),
        arguments.getRandom(),
        arguments.getRotation().rotate(rotation1), pos.getX() << 4, pos.getZ() << 4);
    }).orElseGet(() -> {
      com.dfsek.terra.api.config.PackIssues.missing(arguments.getWorld().getPack(), "Structure", app);
      return false;
    });
  }
  
  @Override
  public Position position() {
    return position;
  }
}
