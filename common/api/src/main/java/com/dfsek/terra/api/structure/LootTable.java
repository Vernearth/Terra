/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.structure;

import com.dfsek.terra.api.inventory.*;
import org.jetbrains.annotations.ApiStatus.Experimental;

import java.util.*;


@Experimental
public interface LootTable {
  /**
   * Fills an Inventory with loot.
   *
   * @param i The Inventory to fill.
   * @param r The The Random instance to use.
   */
  void fillInventory(Inventory i, Random r);
  
  /**
   * Fetches a list of ItemStacks from the loot table using the given Random instance.
   *
   * @param r The Random instance to use.
   * @return List&lt;ItemStack&gt; - The list of loot fetched.
   */
  List<ItemStack> getLoot(Random r);
}
