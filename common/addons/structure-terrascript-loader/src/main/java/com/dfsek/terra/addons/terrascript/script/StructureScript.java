/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script;

import com.dfsek.terra.addons.terrascript.parser.Parser;
import com.dfsek.terra.addons.terrascript.parser.lang.*;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.FunctionBuilder;
import com.dfsek.terra.addons.terrascript.script.builders.*;
import com.dfsek.terra.addons.terrascript.script.functions.*;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.registry.Registry;
import com.dfsek.terra.api.registry.key.*;
import com.dfsek.terra.api.structure.*;
import com.dfsek.terra.api.util.*;
import com.dfsek.terra.api.util.vector.Vector3Int;
import com.dfsek.terra.api.world.WritableWorld;
import org.apache.commons.io.IOUtils;
import org.slf4j.*;

import java.io.*;
import java.nio.charset.Charset;
import java.util.*;


public class StructureScript implements Structure, Keyed<StructureScript> {
  private static final Logger LOGGER = LoggerFactory.getLogger(StructureScript.class);
  private final Executable block;
  private final RegistryKey id;
  
  private final String profile;
  private final Platform platform;
  
  @SuppressWarnings("rawtypes")
  public StructureScript(InputStream inputStream, RegistryKey id, Platform platform, Registry<Structure> registry,
                         Registry<LootTable> lootRegistry,
                         Registry<FunctionBuilder> functionRegistry) {
    Parser parser;
    try {
      parser = new Parser(IOUtils.toString(inputStream, Charset.defaultCharset()));
    } catch (IOException e) {
      throw new RuntimeException(e);
    }
    this.id = id;
    this.profile = "terrascript_direct:" + id;
    this.platform = platform;
    
    functionRegistry.forEach((key, function) -> parser.registerFunction(key.getID(), function)); // Register registry functions.
    
    parser
      .registerFunction("block", "setblock", new BlockFunctionBuilder(platform))
      .registerFunction("debugBlock", new BlockFunctionBuilder(platform))
      .registerFunction("structure", new StructureFunctionBuilder(registry, platform))
      .registerFunction("randomInt", new RandomFunctionBuilder())
      .registerFunction("recursions", new RecursionsFunctionBuilder())
      .registerFunction("setMark", new SetMarkFunctionBuilder())
      .registerFunction("getMark", new GetMarkFunctionBuilder())
      .registerFunction("pull", new PullFunctionBuilder(platform))
      .registerFunction("loot", new LootFunctionBuilder(platform, lootRegistry, this))
      .registerFunction("entity", "setEntity", new EntityFunctionBuilder(platform))
      .registerFunction("getBiome", new BiomeFunctionBuilder(platform))
      .registerFunction("getBlock", new CheckBlockFunctionBuilder())
      .registerFunction("state", new StateFunctionBuilder(platform))
      .registerFunction("setWaterlog", new UnaryBooleanFunctionBuilder((waterlog, args) -> args.setWaterlog(waterlog)))
      .registerFunction("originX", new ZeroArgFunctionBuilder<Number>(arguments -> arguments.getOrigin().getX(), Returnable.ReturnType.NUMBER))
      .registerFunction("originY", new ZeroArgFunctionBuilder<Number>(arguments -> arguments.getOrigin().getY(), Returnable.ReturnType.NUMBER))
      .registerFunction("originZ", new ZeroArgFunctionBuilder<Number>(arguments -> arguments.getOrigin().getZ(), Returnable.ReturnType.NUMBER))
      .registerFunction("rotation", new ZeroArgFunctionBuilder<>(arguments -> arguments.getRotation().toString(), Returnable.ReturnType.STRING))
      .registerFunction("rotationDegrees", new ZeroArgFunctionBuilder<>(arguments -> arguments.getRotation().getDegrees(), Returnable.ReturnType.NUMBER))
      .registerFunction("print", new UnaryStringFunctionBuilder(string -> LOGGER.info("[TerraScript:{}] {}", id, string)))
      .registerFunction("abs", new UnaryNumberFunctionBuilder(number -> Math.abs(number.doubleValue())))
      .registerFunction("pow2", "squared", new UnaryNumberFunctionBuilder(number -> {
        var n = number.doubleValue();
        return n * n;
      }))
      .registerFunction("pow3", "cubed", new UnaryNumberFunctionBuilder(number -> {
        var n = number.doubleValue();
        return n * n * n;
      }))
      .registerFunction("pow4", new UnaryNumberFunctionBuilder(number -> {
        var n = number.doubleValue();
        return n * n * n * n;
      }))
      .registerFunction("pow", new BinaryNumberFunctionBuilder((number, number2) -> Math.pow(number.doubleValue(), number2.doubleValue())))
      .registerFunction("sqrt", new UnaryNumberFunctionBuilder(number -> Math.sqrt(number.doubleValue())))
      .registerFunction("rsqrt", new UnaryNumberFunctionBuilder(number -> MathUtil.invSqrt(number.doubleValue())))
      .registerFunction("floor", new UnaryNumberFunctionBuilder(number -> Math.floor(number.doubleValue())))
      .registerFunction("ceil", new UnaryNumberFunctionBuilder(number -> Math.ceil(number.doubleValue())))
      .registerFunction("log", new UnaryNumberFunctionBuilder(number -> Math.log(number.doubleValue())))
      .registerFunction("round", new UnaryNumberFunctionBuilder(number -> Math.round(number.doubleValue())))
      .registerFunction("sin", new UnaryNumberFunctionBuilder(number -> MathUtil.sin(number.doubleValue())))
      .registerFunction("cos", new UnaryNumberFunctionBuilder(number -> MathUtil.cos(number.doubleValue())))
      .registerFunction("tan", new UnaryNumberFunctionBuilder(number -> MathUtil.tan(number.doubleValue())))
      .registerFunction("asin", new UnaryNumberFunctionBuilder(number -> Math.asin(number.doubleValue())))
      .registerFunction("acos", new UnaryNumberFunctionBuilder(number -> Math.acos(number.doubleValue())))
      .registerFunction("atan", new UnaryNumberFunctionBuilder(number -> Math.atan(number.doubleValue())))
      .registerFunction("max", new BinaryNumberFunctionBuilder((number, number2) -> Math.max(number.doubleValue(), number2.doubleValue())))
      .registerFunction("min", new BinaryNumberFunctionBuilder((number, number2) -> Math.min(number.doubleValue(), number2.doubleValue())))
      
      // new functions
      .registerFunction("atan2", new BinaryNumberFunctionBuilder((number, number2) -> Math.atan2(number.doubleValue(), number2.doubleValue())))
      .registerFunction("hypot", new BinaryNumberFunctionBuilder((number, number2) -> Math.hypot(number.doubleValue(), number2.doubleValue())))
      .registerFunction("sign", new UnaryNumberFunctionBuilder(number -> Math.signum(number.doubleValue())))
      .registerFunction("mod", new BinaryNumberFunctionBuilder((number, number2) -> number.doubleValue() % number2.doubleValue()))
      .registerFunction("itemFrame", new ItemFrameFunctionBuilder(platform))
      .registerFunction("randomDouble", new RandomDoubleFunctionBuilder())
      .registerFunction("chance", new ChanceFunctionBuilder())
      .registerFunction("lootVanilla", new LootVanillaFunctionBuilder())
      .registerFunction("rotate2D", new Rotation2DFunctionBuilder())
      .registerFunction("rotate3D", new Rotation3DFunctionBuilder())
      .registerFunction("randomIntStep", new RandomIntStepFunctionBuilder())
      .registerFunction("randomDoubleStep", new RandomDoubleStepFunctionBuilder())
      .registerFunction("select", new SelectFunctionBuilder())
      .registerFunction("clamp", new ClampFunctionBuilder())
      .registerFunction("lerp", new LerpFunctionBuilder())
      .registerFunction("distance", new DistanceFunctionBuilder())
      .registerFunction("ternary", new IfFunctionBuilder())
      .registerFunction("range", new RangeFunctionBuilder());
    
    if (!platform.getTerraConfig().isDebugScript()) {
      parser.ignoreFunction("debugBlock");
    }
    
    block = parser.parse();
  }
  
  @Override
  @SuppressWarnings("try")
  public boolean generate(Vector3Int pos, WritableWorld world, Random random, Rotation rotation) {
    platform.getProfiler().push(profile);
    boolean result = applyBlock(new TerraImplementationArguments(pos, rotation, random, world, 0));
    platform.getProfiler().pop(profile);
    return result;
  }
  
  public boolean generate(Vector3Int location, WritableWorld world, Random random, Rotation rotation, int recursions) {
    platform.getProfiler().push(profile);
    boolean result = applyBlock(new TerraImplementationArguments(location, rotation, random, world, recursions));
    platform.getProfiler().pop(profile);
    return result;
  }
  
  private boolean applyBlock(TerraImplementationArguments arguments) {
    try {
      return block.execute(arguments);
    } catch (RuntimeException e) {
      LOGGER.error("Failed to generate structure at {}", arguments.getOrigin(), e);
      return false;
    }
  }
  
  @Override
  public RegistryKey getRegistryKey() {
    return id;
  }
}
