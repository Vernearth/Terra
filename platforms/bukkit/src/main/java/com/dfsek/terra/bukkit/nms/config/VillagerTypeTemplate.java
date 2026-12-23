package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.VillagerType;


public class VillagerTypeTemplate implements ObjectTemplate<VillagerType> {
  @Value("id")
  @Default
  private Identifier id = null;
  
  @Override
  public VillagerType get() {
    return BuiltInRegistries.VILLAGER_TYPE.get(id).orElseThrow().value();
  }
}
