package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.util.Range;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;


public class SpawnEntryTemplate implements ObjectTemplate<SpawnEntryTemplate> {
  @Value("type")
  @Default
  private EntityType<?> type = null;
  
  @Value("weight")
  @Default
  private Integer weight = 1;
  
  @Value("group-size")
  @Default
  private @Meta Range groupSize = null;
  
  @Value("mass")
  @Default
  private Double mass = null;
  
  @Value("gravity")
  @Default
  private Double gravity = null;
  
  public SpawnerData getSpawnerData() {
    if (type == null) {
      return null;
    }
    
    if (groupSize == null) {
      return new SpawnerData(type, net.minecraft.util.valueproviders.ConstantInt.of(1));
    } else {
      return new SpawnerData(type, net.minecraft.util.valueproviders.UniformInt.of(groupSize.getMin(), groupSize.getMax()));
    }
  }
  
  @Override
  public SpawnEntryTemplate get() {
    return this;
  }
  
  public EntityType<?> getType() {
    return type;
  }
  
  public Double getMass() {
    return mass;
  }
  
  public Double getGravity() {
    return gravity;
  }
    
    public Integer getWeight() {
        return weight;
    }
}
