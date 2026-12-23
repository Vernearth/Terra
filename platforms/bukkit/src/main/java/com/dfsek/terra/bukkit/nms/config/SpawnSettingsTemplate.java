package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import net.minecraft.world.level.biome.MobSpawnSettings;

import java.util.List;


public class SpawnSettingsTemplate implements ObjectTemplate<MobSpawnSettings> {
  
  @Value("spawns")
  @Default
  private List<SpawnTypeConfig> spawns = null;
  
  @Value("costs")
  @Default
  private List<SpawnCostConfig> costs = null;
  
  // spawning.probability and spawning.inherit: see VanillaBiomeProperties.
  
  @Override
  public MobSpawnSettings get() {
    MobSpawnSettings.Builder builder = new MobSpawnSettings.Builder();
    
    if (spawns != null) {
      for (SpawnTypeConfig spawn : spawns) {
        var group = spawn.getGroup();
        for (var entry : spawn.getEntries()) {
          var data = entry.getSpawnerData();
          builder.addSpawn(data.type(), group, entry.getWeight(), data.count());
          if (entry.getGravity() != null && entry.getMass() != null) {
            builder.addMobSpawnCost(entry.getType(), entry.getMass(), entry.getGravity());
          }
        }
      }
    }
    
    if (costs != null) {
      for (var cost : costs) {
        builder.addMobSpawnCost(cost.getType(), cost.getMass(), cost.getGravity());
      }
    }
    
    return builder.build();
  }
}
