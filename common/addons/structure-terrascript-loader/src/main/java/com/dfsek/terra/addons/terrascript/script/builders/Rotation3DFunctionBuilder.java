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


public class Rotation3DFunctionBuilder implements FunctionBuilder<Function<Number>> {
  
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
        double y = ((Returnable<Number>) argumentList.get(1)).apply(implementationArguments, scope).doubleValue();
        double z = ((Returnable<Number>) argumentList.get(2)).apply(implementationArguments, scope).doubleValue();
        String coordinate = ((Returnable<String>) argumentList.get(6)).apply(implementationArguments, scope);
        
        double[] trigValues = getTrigValues(argumentList, implementationArguments, scope);
        
        double[] rotated = rotate3D(x, y, z, trigValues);
        
        return switch (coordinate.toLowerCase()) {
          case "x" -> Math.round(rotated[0]);
          case "y" -> Math.round(rotated[1]);
          case "z" -> Math.round(rotated[2]);
          default -> throw new IllegalArgumentException("Coordinate must be 'x', 'y', or 'z', got: " + coordinate);
        };
      }
      
      private double[] getTrigValues(List<Returnable<?>> args, ImplementationArguments implArgs, Scope scope) {
        if (args.size() >= 13) {
          return new double[] {
            ((Returnable<Number>) args.get(7)).apply(implArgs, scope).doubleValue(),  // cosYaw
            ((Returnable<Number>) args.get(8)).apply(implArgs, scope).doubleValue(),  // sinYaw
            ((Returnable<Number>) args.get(9)).apply(implArgs, scope).doubleValue(),  // cosPitch
            ((Returnable<Number>) args.get(10)).apply(implArgs, scope).doubleValue(), // sinPitch
            ((Returnable<Number>) args.get(11)).apply(implArgs, scope).doubleValue(), // cosRoll
            ((Returnable<Number>) args.get(12)).apply(implArgs, scope).doubleValue()  // sinRoll
          };
        } else {
          double yawRad = Math.toRadians(((Returnable<Number>) args.get(3)).apply(implArgs, scope).doubleValue());
          double pitchRad = Math.toRadians(((Returnable<Number>) args.get(4)).apply(implArgs, scope).doubleValue());
          double rollRad = Math.toRadians(((Returnable<Number>) args.get(5)).apply(implArgs, scope).doubleValue());
          
          return new double[] {
            Math.cos(yawRad), Math.sin(yawRad),
            Math.cos(pitchRad), Math.sin(pitchRad),
            Math.cos(rollRad), Math.sin(rollRad)
          };
        }
      }
      
      private double[] rotate3D(double x, double y, double z, double[] trig) {
        double cosYaw = trig[0], sinYaw = trig[1];
        double cosPitch = trig[2], sinPitch = trig[3];
        double cosRoll = trig[4], sinRoll = trig[5];
        
        double x1 = x * cosYaw - z * sinYaw;
        double z1 = x * sinYaw + z * cosYaw;
        
        double y2 = y * cosPitch - z1 * sinPitch;
        double z2 = y * sinPitch + z1 * cosPitch;
        
        double x3 = x1 * cosRoll - y2 * sinRoll;
        double y3 = x1 * sinRoll + y2 * cosRoll;
        
        return new double[] {x3, y3, z2};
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
      case 0, 1, 2, 3, 4, 5, 7, 8, 9, 10, 11, 12 -> Returnable.ReturnType.NUMBER;
      case 6 -> Returnable.ReturnType.STRING;
      default -> null;
    };
  }
}
