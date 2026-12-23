package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.*;
import net.minecraft.world.entity.EntityType;


public class EntityTypeTemplate implements ObjectTemplate<EntityType<?>> {
  
  @Value("id")
  @Default
  private Identifier id = null;

  @Override
  public EntityType<?> get() {
    return BuiltInRegistries.ENTITY_TYPE.get(id).orElseThrow().value();
  }
}
