/*
 * This file is part of Terra.
 *
 * Terra is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Terra is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Terra.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.dfsek.terra.bukkit.handles;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.entity.EntityType;
import com.dfsek.terra.api.handle.WorldHandle;
import com.dfsek.terra.bukkit.util.BukkitUtils;
import com.dfsek.terra.bukkit.world.block.BukkitTag;
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState;
import org.bukkit.*;
import org.jetbrains.annotations.NotNull;
import org.slf4j.*;


public class BukkitWorldHandle implements WorldHandle {
  private static final Logger logger = LoggerFactory.getLogger(BukkitWorldHandle.class);
  private final BlockState air;
  
  public BukkitWorldHandle() {
    this.air = BukkitBlockState.newInstance(Material.AIR.createBlockData());
  }
  
  @Override
  public synchronized @NotNull BlockState createBlockState(@NotNull String data) {
    if (data.startsWith("nexo:")) {
      return BukkitUtils.blockDataFromString(data);
    }
    
    if (data.equals("minecraft:grass")) {
      logger.info("Replacing block data: minecraft:grass to minecraft:short_grass");
      return BukkitBlockState.newInstance(Material.SHORT_GRASS.createBlockData());
    }
    
    try {
      org.bukkit.block.data.BlockData bukkitData = Bukkit.createBlockData(data);
      return BukkitBlockState.newInstance(bukkitData);
    } catch (IllegalArgumentException e) {
      String reason = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
      if (!com.dfsek.terra.config.diagnostic.PackReports.warn(null, pack -> pack.unknownBlock(data, reason))) {
        logger.error("Block not found: {}. Air is placed instead. ({})", data, reason);
      }
      return air;
    }
  }
  
  @Override
  public synchronized BlockState findBlockState(@NotNull String data) {
    if (data.startsWith("nexo:")) return BukkitUtils.blockDataFromString(data);
    try {
      return BukkitBlockState.newInstance(Bukkit.createBlockData(data));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
  
  @Override
  public java.util.Collection<String> blockNames() {
    return org.bukkit.Registry.BLOCK.stream().map(block -> block.getKey().getKey()).toList();
  }
  
  @Override
  public @NotNull com.dfsek.terra.api.block.Tag createTag(@NotNull String data) {
    var namespace = NamespacedKey.fromString(data);
    if (namespace == null) throw new IllegalArgumentException("Invalid tag: " + data);
    var tagImpl = Bukkit.getTag(Tag.REGISTRY_BLOCKS, namespace, Material.class);
    return new BukkitTag(tagImpl);
  }
  
  @Override
  public @NotNull BlockState air() {
    return air;
  }
  
  @Override
  public @NotNull EntityType getEntity(@NotNull String id) {
    return BukkitUtils.getEntityType(id);
  }
}
