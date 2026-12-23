/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.biome;

import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.config.*;
import com.dfsek.terra.api.util.reflection.TypeKey;
import com.dfsek.terra.api.world.biome.Biome;

import static com.dfsek.terra.api.world.biome.Biome.BIOME_TYPE_TOKEN;


public class BiomeConfigType implements ConfigType<BiomeTemplate, Biome> {
  private final BiomeFactory factory = new BiomeFactory();
  
  @Override
  public BiomeTemplate getTemplate(ConfigPack pack, Platform platform) {
    return new BiomeTemplate(pack, platform);
  }
  
  @Override
  public ConfigFactory<BiomeTemplate, Biome> getFactory() {
    return factory;
  }
  
  @Override
  public TypeKey<Biome> getTypeKey() {
    return BIOME_TYPE_TOKEN;
  }
}
