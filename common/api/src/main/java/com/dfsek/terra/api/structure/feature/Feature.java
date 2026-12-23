/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.structure.feature;

import com.dfsek.terra.api.registry.key.StringIdentifiable;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.world.WritableWorld;


import java.util.Map;


public interface Feature extends StringIdentifiable {
  Structure getStructure(WritableWorld world, int x, int y, int z);
  
  /** Every structure it can place, with how common each one is. */
  default Map<Structure, Integer> getStructures() {
    return Map.of();
  }
  
  Distributor getDistributor();
  
  Locator getLocator();
}
