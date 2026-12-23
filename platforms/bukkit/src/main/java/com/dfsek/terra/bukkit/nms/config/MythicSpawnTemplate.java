package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Value;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.util.Range;


/**
 * An entry of {@code mythic-spawns} in a biome: a MythicMobs mob that joins the biome's natural spawning
 * with a weight, like the vanilla entries of {@code spawning}.
 *
 * <pre>
 * mythic-spawns:
 *   - mob: SKELETAL_KNIGHT       # internal MythicMobs mob id
 *     category: MONSTER          # MONSTER | ANIMAL | AMBIENT | WATER_ANIMAL | WATER_AMBIENT | UNDERGROUND_WATER_CREATURE | AXOLOTL
 *     weight: 20                 # same weight scale as vanilla spawns (zombie = 95, skeleton = 100...)
 *     group-size: { min: 1, max: 2 }
 *     level: { min: 1, max: 3 }
 *     y: { min: -64, max: 320 }  # optional
 * </pre>
 */
public class MythicSpawnTemplate implements ObjectTemplate<MythicSpawnTemplate> {
  @Value("mob")
  @Default
  private String mob = null;

  @Value("category")
  @Default
  private String category = "MONSTER";

  @Value("weight")
  @Default
  private Integer weight = 1;

  @Value("group-size")
  @Default
  private @Meta Range groupSize = null;

  @Value("level")
  @Default
  private @Meta Range level = null;

  @Value("y")
  @Default
  private @Meta Range y = null;

  @Override
  public MythicSpawnTemplate get() {
    return this;
  }

  public String getMob() {
    return mob;
  }

  public String getCategory() {
    return category;
  }

  public int getWeight() {
    return weight == null ? 1 : Math.max(0, weight);
  }

  public Range getGroupSize() {
    return groupSize;
  }

  public Range getLevel() {
    return level;
  }

  public Range getY() {
    return y;
  }
}
