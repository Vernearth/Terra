/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script.builders;

import com.dfsek.terra.addons.terrascript.parser.lang.*;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.*;
import com.dfsek.terra.addons.terrascript.tokenizer.Position;

import java.util.List;


public class Rotation2DFunctionBuilder implements FunctionBuilder<Function<Number>> {
  
  @Override
  public Function<Number> build(List<Returnable<?>> argumentList, Position position) {
    return new Function<>() {
      @Override
      public ReturnType returnType() {
        return ReturnType.NUMBER;
      }
      
      @Override
      public Number apply(ImplementationArguments implementationArguments, Scope scope) {
        double x = ((Returnable<Number>) argumentList.get(0)).apply(implementationArguments, scope).doubleValue();
        double z = ((Returnable<Number>) argumentList.get(1)).apply(implementationArguments, scope).doubleValue();
        String coordinate = ((Returnable<String>) argumentList.get(3)).apply(implementationArguments, scope);
        
        double[] cosSin = getCosSin(argumentList, implementationArguments, scope);
        double cosAngle = cosSin[0];
        double sinAngle = cosSin[1];
        
        double rotatedX = x * cosAngle - z * sinAngle;
        double rotatedZ = x * sinAngle + z * cosAngle;
        
        return switch (coordinate.toLowerCase()) {
          case "x" -> Math.round(rotatedX);
          case "z" -> Math.round(rotatedZ);
          default -> throw new IllegalArgumentException("Coordinate must be 'x' or 'z', got: " + coordinate);
        };
      }
      
      private double[] getCosSin(List<Returnable<?>> args, ImplementationArguments implArgs, Scope scope) {
        if (args.size() >= 6) {
          return new double[] {
            ((Returnable<Number>) args.get(4)).apply(implArgs, scope).doubleValue(),
            ((Returnable<Number>) args.get(5)).apply(implArgs, scope).doubleValue()
          };
        } else {
          double radians = Math.toRadians(((Returnable<Number>) args.get(2)).apply(implArgs, scope).doubleValue());
          return new double[] {Math.cos(radians), Math.sin(radians)};
        }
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
    return switch (position) {
      case 0, 1, 2, 4, 5 -> Returnable.ReturnType.NUMBER;
      case 3 -> Returnable.ReturnType.STRING;
      default -> null;
    };
  }
}
