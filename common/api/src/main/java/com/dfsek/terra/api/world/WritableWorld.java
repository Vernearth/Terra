package com.dfsek.terra.api.world;

import com.dfsek.terra.api.block.entity.Container;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.entity.*;
import com.dfsek.terra.api.inventory.ItemStack;
import com.dfsek.terra.api.registry.CheckedRegistry;
import com.dfsek.terra.api.structure.LootTable;
import com.dfsek.terra.api.util.vector.*;
import com.dfsek.terra.api.world.chunk.ChunkAccess;
import com.dfsek.terra.api.world.chunk.generation.util.Column;
import org.jetbrains.annotations.NotNull;

import java.util.Random;


public interface WritableWorld extends ReadableWorld, ChunkAccess {
  @Override
  default void setBlock(int x, int y, int z, BlockState data, boolean physics) {
    setBlockState(x, y, z, data, physics);
  }
  
  @Override
  @NotNull
  default BlockState getBlock(int x, int y, int z) {
    return getBlockState(x, y, z);
  }
  
  default void setBlockState(Vector3 position, BlockState data, boolean physics) {
    setBlockState(position.getBlockX(), position.getBlockY(), position.getBlockZ(), data, physics);
  }
  
  default void setBlockState(Vector3.Mutable position, BlockState data, boolean physics) {
    setBlockState(position.getBlockX(), position.getBlockY(), position.getBlockZ(), data, physics);
  }
  
  default void setBlockState(Vector3Int position, BlockState data, boolean physics) {
    setBlockState(position.getX(), position.getY(), position.getZ(), data, physics);
  }
  
  default void setBlockState(Vector3Int.Mutable position, BlockState data, boolean physics) {
    setBlockState(position.getX(), position.getY(), position.getZ(), data, physics);
  }
  
  default void setBlockState(Vector3 position, BlockState data) {
    setBlockState(position, data, false);
  }
  
  default void setBlockState(Vector3.Mutable position, BlockState data) {
    setBlockState(position, data, false);
  }
  
  default void setBlockState(Vector3Int position, BlockState data) {
    setBlockState(position, data, false);
  }
  
  default void setBlockState(Vector3Int.Mutable position, BlockState data) {
    setBlockState(position, data, false);
  }
  
  default void setBlockState(int x, int y, int z, BlockState data) {
    setBlockState(x, y, z, data, false);
  }
  
  void setBlockState(int x, int y, int z, BlockState data, boolean physics);
  
  default Entity spawnEntity(Vector3 location, EntityType entityType) {
    return spawnEntity(location.getX(), location.getY(), location.getZ(), entityType);
  }
  
  Entity spawnEntity(double x, double y, double z, EntityType entityType);
  
  ItemFrame spawnItemFrame(double x, double y, double z, ItemStack item);
  
  default ItemFrame spawnItemFrame(Vector3 location, ItemStack item) {
    return spawnItemFrame(location.getX(), location.getY(), location.getZ(), item);
  }
  
  default BufferedWorld buffer(int offsetX, int offsetY, int offsetZ) {
    return BufferedWorld
      .builder(this)
      .offsetX(offsetX)
      .offsetY(offsetY)
      .offsetZ(offsetZ)
      .build();
  }
  
  default BufferedWorld.Builder buffer() {
    return BufferedWorld.builder(this);
  }
  
  default Column<WritableWorld> column(int x, int z) {
    return new Column<>(x, z, this);
  }
  
  default void lootTable(int x, int y, int z, LootTable table) {
    var blockEntity = getBlockEntity(x, y, z);
    if (blockEntity instanceof Container container) {
      table.fillInventory(container.getInventory(), new Random(x + y + z + getSeed()));
      blockEntity.update(false);
    }
  }
  
  default void lootTable(int x, int y, int z, String lootTable, CheckedRegistry<LootTable> registry) {
    registry.getByID(lootTable).ifPresent(table -> lootTable(x, y, z, table));
  }
  
  void lootTableVanilla(int x, int y, int z, String lootTable);
  
  void addNaturalSpawn(String key, int minX, int minY, int minZ, int maxX, int maxY, int maxZ);
}
