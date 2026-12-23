package com.dfsek.terra.bukkit.structure.config;

import com.dfsek.terra.bukkit.structure.Assembly;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.config.*;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.util.reflection.TypeKey;

public class AssemblyConfigType implements ConfigType<AssemblyTemplate, Structure> {
  public static final TypeKey<Structure> ASSEMBLY_TYPE_TOKEN = new TypeKey<>() {
  };
  
  
  @Override
  public AssemblyTemplate getTemplate(ConfigPack pack, Platform platform) {
    return new AssemblyTemplate();
  }
  
  @Override
  public ConfigFactory<AssemblyTemplate, Structure> getFactory() {
    return (config, platform, pack, id) -> new Assembly(config, pack);
  }
  
  @Override
  public TypeKey<Structure> getTypeKey() {
    return ASSEMBLY_TYPE_TOKEN;
  }
}
