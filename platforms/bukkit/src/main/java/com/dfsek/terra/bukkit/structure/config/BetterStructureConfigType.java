package com.dfsek.terra.bukkit.structure.config;

import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.config.*;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.util.reflection.TypeKey;

public class BetterStructureConfigType implements ConfigType<BetterStructureTemplate, Structure> {
  public static final TypeKey<Structure> BETTER_STRUCTURE_TYPE_TOKEN = new TypeKey<>() {
  };
  
  private final BetterStructureFactory factory = new BetterStructureFactory();
  
  @Override
  public BetterStructureTemplate getTemplate(ConfigPack pack, Platform platform) {
    return new BetterStructureTemplate();
  }
  
  @Override
  public ConfigFactory<BetterStructureTemplate, Structure> getFactory() {
    return factory;
  }
  
  @Override
  public TypeKey<Structure> getTypeKey() {
    return BETTER_STRUCTURE_TYPE_TOKEN;
  }
}
