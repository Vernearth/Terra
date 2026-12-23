package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import net.minecraft.world.entity.MobCategory;

import java.util.List;


public class SpawnTypeConfig implements ObjectTemplate<SpawnTypeConfig> {
  @Value("group")
  @Default
  private MobCategory group = null;
  
  @Value("entries")
  @Default
  private List<SpawnEntryTemplate> entries = null;
  
  public MobCategory getGroup() {
    return group;
  }
  
  public List<SpawnEntryTemplate> getEntries() {
    return entries;
  }
  
  @Override
  public SpawnTypeConfig get() {
    return this;
  }
}
