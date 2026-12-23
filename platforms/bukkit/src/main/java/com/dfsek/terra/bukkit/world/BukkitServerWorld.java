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

package com.dfsek.terra.bukkit.world;

import com.destroystokyo.paper.loottable.LootableInventory;
import com.dfsek.terra.api.block.entity.BlockEntity;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.entity.*;
import com.dfsek.terra.api.inventory.ItemStack;
import com.dfsek.terra.api.postgen.PostgenCallback;
import com.dfsek.terra.api.world.*;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.api.world.chunk.Chunk;
import com.dfsek.terra.api.world.chunk.generation.ChunkGenerator;
import com.dfsek.terra.bukkit.BukkitEntity;
import com.dfsek.terra.bukkit.entity.BukkitItemFrame;
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper;
import com.dfsek.terra.bukkit.util.NaturalSpawnUtils;
import com.dfsek.terra.bukkit.world.block.state.BukkitBlockEntity;
import com.dfsek.terra.bukkit.world.entity.BukkitEntityType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.loot.*;


public class BukkitServerWorld implements ServerWorld {
  private final org.bukkit.World delegate;
  
  public BukkitServerWorld(org.bukkit.World delegate) {
    this.delegate = delegate;
  }
  
  @Override
  public void lootTableVanilla(int x, int y, int z, String lootTable) {
    // A name of the list of Bukkit (PILLAGER_OUTPOST) or a key of a loot table (minecraft:chests/simple_dungeon, or a data pack's).
    LootTable table = com.dfsek.terra.bukkit.util.Loot.find(lootTable);
    if (table == null) return;
    
    var state = delegate.getBlockState(x, y, z);
    if (state instanceof LootableInventory lootable) {
      lootable.setLootTable(table);
      state.update(true, false);
    }
  }
  
  @Override
  public void addNaturalSpawn(String key, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    var namespace = ResourceKey.create(Registries.STRUCTURE, Identifier.parse(key));
    var centerX = minX + (maxX - minX) / 2;
    var centerZ = minZ + (maxZ - minZ) / 2;
    var chunkAccess = ((CraftWorld) delegate).getHandle().getChunk(centerX, centerZ);
    NaturalSpawnUtils.INSTANCE.registerNaturalSpawns(chunkAccess, namespace, minX, minY, minZ, maxX, maxY, maxZ, chunkAccess.getPos());
  }
  
  @Override
  public Entity spawnEntity(double x, double y, double z, EntityType entityType) {
    return new BukkitEntity(delegate.spawnEntity(new Location(delegate, x, y, z), ((BukkitEntityType) entityType).getHandle()));
  }
  
  @Override
  public ItemFrame spawnItemFrame(double x, double y, double z, ItemStack item) {
    return new BukkitItemFrame(delegate.spawnEntity(new Location(delegate, x, y, z), new BukkitEntityType(org.bukkit.entity.EntityType.ITEM_FRAME).getHandle()), item);
  }
  
  @Override
  public void addPostgenCallback(int globalX, int globalZ, PostgenCallback callback) {
    // imediatelly call postgen
    callback.postgen(this, getChunkAt(globalX, globalZ));
  }
  
  @Override
  public void setBlockState(int x, int y, int z, BlockState data, boolean physics) {
    delegate.getBlockAt(x, y, z).setBlockData(BukkitAdapter.adapt(data), physics);
  }
  
  @Override
  public long getSeed() {
    return delegate.getSeed();
  }
  
  @Override
  public int getMaxHeight() {
    return delegate.getMaxHeight();
  }
  
  @Override
  public Chunk getChunkAt(int x, int z) {
    return BukkitAdapter.adapt(delegate.getChunkAt(x, z));
  }
  
  @Override
  public BlockState getBlockState(int x, int y, int z) {
    return BukkitAdapter.adapt(delegate.getBlockAt(x, y, z).getBlockData());
  }
  
  @Override
  public BlockEntity getBlockEntity(int x, int y, int z) {
    return BukkitBlockEntity.newInstance(delegate.getBlockAt(x, y, z).getState());
  }
  
  @Override
  public int getHeightAt(int x, int z) {
    return delegate.getHighestBlockYAt(x, z);
  }
  
  @Override
  public int getHeightAt(int x, int z, HeightMap heightMap) {
    return delegate.getHighestBlockYAt(x, z, BukkitAdapter.adapt(heightMap));
  }
  
  @Override
  public int getMinHeight() {
    return delegate.getMinHeight();
  }
  
  @Override
  public ChunkGenerator getGenerator() {
    return ((BukkitChunkGeneratorWrapper) delegate.getGenerator()).getHandle();
  }
  
  @Override
  public BiomeProvider getBiomeProvider() {
    return ((BukkitChunkGeneratorWrapper) delegate.getGenerator()).getPack().getBiomeProvider();
  }
  
  @Override
  public ConfigPack getPack() {
    return ((BukkitChunkGeneratorWrapper) delegate.getGenerator()).getPack();
  }
  
  @Override
  public boolean isTerraWorld() {
    return delegate.getGenerator() instanceof BukkitChunkGeneratorWrapper;
  }
  
  @Override
  public org.bukkit.World getHandle() {
    return delegate;
  }
  
  @Override
  public int hashCode() {
    return delegate.hashCode();
  }
  
  @Override
  public boolean equals(Object obj) {
    if (!(obj instanceof BukkitServerWorld other)) return false;
    return other.delegate.equals(delegate);
  }
  
  @Override
  public String toString() {
    return delegate.toString();
  }
}
