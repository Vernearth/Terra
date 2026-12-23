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
import com.dfsek.terra.api.world.chunk.generation.*;
import com.dfsek.terra.bukkit.BukkitEntity;
import com.dfsek.terra.bukkit.entity.BukkitItemFrame;
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper;
import com.dfsek.terra.bukkit.listeners.PostgenListener;
import com.dfsek.terra.bukkit.postgen.AddNaturalSpawnPostgenCallback;
import com.dfsek.terra.bukkit.util.BukkitUtils;
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState;
import com.dfsek.terra.bukkit.world.block.state.BukkitBlockEntity;
import com.dfsek.terra.bukkit.world.entity.BukkitEntityType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.loot.*;
import org.slf4j.*;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;


public class BukkitProtoWorld implements ProtoWorld {
  private static final Logger LOGGER = LoggerFactory.getLogger(BukkitProtoWorld.class);
  private static final AtomicBoolean warn = new AtomicBoolean(true);
  private final LimitedRegion delegate;
  private final BlockState air;
  
  private final BiomeProvider biomeProvider;
  
  public BukkitProtoWorld(LimitedRegion delegate, BlockState air, BiomeProvider provider) {
    this.delegate = delegate;
    this.air = air;
    this.biomeProvider = provider;
    this.minHeight = delegate.getWorld().getMinHeight();
  }
  
  @Override
  public LimitedRegion getHandle() {
    return delegate;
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
    addPostgenCallback(minX, minZ, new AddNaturalSpawnPostgenCallback(namespace, minX, minY, minZ, maxX, maxY, maxZ));
  }
  
  @Override
  public void setBlockState(int x, int y, int z, BlockState data, boolean physics) {
    access(x, y, z, () -> {
      BlockData bukkitData = BukkitAdapter.adapt(data);
      delegate.setBlockData(x, y, z, bukkitData);
      if (com.dfsek.terra.bukkit.util.Joints.joins(((org.bukkit.craftbukkit.block.data.CraftBlockData) bukkitData).getState())) {
        chunk(x >> 4, z >> 4).markPosForPostProcessing(new net.minecraft.core.BlockPos(x, y, z));
      }
      if (physics) {
        if (BukkitUtils.isLiquid(bukkitData)) {
          delegate.scheduleFluidUpdate(x, y, z);
        } else {
          delegate.scheduleBlockUpdate(x, y, z);
        }
      }
    });
  }
  
  @Override
  public long getSeed() {
    return delegate.getWorld().getSeed();
  }
  
  @Override
  public int getMaxHeight() {
    return delegate.getWorld().getMaxHeight();
  }
  
  private net.minecraft.world.level.chunk.ChunkAccess lastChunk;
  private int lastX, lastZ;
  private final int minHeight;
  
  /** Reads come many at a time from the same chunk. */
  private net.minecraft.world.level.chunk.ChunkAccess chunk(int x, int z) {
    if (lastChunk == null || lastX != x || lastZ != z) {
      lastChunk = ((org.bukkit.craftbukkit.generator.CraftLimitedRegion) delegate).getHandle().getChunk(x, z);
      lastX = x;
      lastZ = z;
    }
    return lastChunk;
  }
  
  @Override
  public com.dfsek.terra.api.world.chunk.generation.util.Column<com.dfsek.terra.api.world.WritableWorld> column(int x, int z) {
    if (!delegate.isInRegion(x, minHeight, z)) return ProtoWorld.super.column(x, z);
    return new RegionColumn(this, chunk(x >> 4, z >> 4), x, z);
  }
  
  @Override
  public BlockState getBlockState(int x, int y, int z) {
    // Hot path (every locator read): same as access(..).orElse(air), without the lambda and Optional per block.
    if (delegate.isInRegion(x, y, z)) {
      // Straight from the region of the game: no block data made for each read.
      var section = chunk(x >> 4, z >> 4).getSection(y - minHeight >> 4);
      return BukkitBlockState.of(section.hasOnlyAir() ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : section.getBlockState(x & 15, y & 15, z & 15));
    }
    warnOutOfRegion(x, y, z);
    return air;
  }
  
  @Override
  public BlockEntity getBlockEntity(int x, int y, int z) {
    return access(x, y, z, () -> BukkitBlockEntity.newInstance(delegate.getBlockState(x, y, z))).orElse(null);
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
    return delegate.getWorld().getMinHeight();
  }
  
  @Override
  public Entity spawnEntity(double x, double y, double z, EntityType entityType) {
    return access((int) x, (int) y, (int) z, () -> new BukkitEntity(delegate.spawnEntity(new Location(delegate.getWorld(), x, y, z), ((BukkitEntityType) entityType).getHandle()))).orElse(null);
  }
  
  @Override
  public ItemFrame spawnItemFrame(double x, double y, double z, ItemStack item) {
    return access((int) x, (int) y, (int) z, () -> new BukkitItemFrame(delegate.spawnEntity(new Location(delegate.getWorld(), x, y, z), new BukkitEntityType(org.bukkit.entity.EntityType.ITEM_FRAME).getHandle()), item)).orElse(null);
  }
  
  @Override
  public void addPostgenCallback(int globalX, int globalZ, PostgenCallback callback) {
    PostgenListener.INSTANCE.addCallback(globalX, globalZ, callback);
  }
    
    @Override
    public boolean isTerraWorld() {
        return true;
    }
    
    @Override
  public ChunkGenerator getGenerator() {
    return ((BukkitChunkGeneratorWrapper) delegate.getWorld().getGenerator()).getHandle();
  }
  
  @Override
  public BiomeProvider getBiomeProvider() {
    return biomeProvider;
  }
  
  @Override
  public ConfigPack getPack() {
    return ((BukkitChunkGeneratorWrapper) delegate.getWorld().getGenerator()).getPack();
  }
  
  @Override
  public int centerChunkX() {
    return delegate.getCenterChunkX();
  }
  
  @Override
  public int centerChunkZ() {
    return delegate.getCenterChunkZ();
  }
  
  @Override
  public ServerWorld getWorld() {
    return new BukkitServerWorld(delegate.getWorld());
  }
  
  @Override
  public boolean isAccessible(int x, int y, int z) {
    return delegate.isInRegion(x, y, z);
  }
  
  private <T> Optional<T> access(int x, int y, int z, Supplier<T> action) {
    if (delegate.isInRegion(x, y, z)) {
      return Optional.of(action.get());
    } else if (warn.getAndSet(false)) {
      LOGGER.warn("Detected world access at coordinates out of bounds: ({}, {}, {}) accessed for region [{}, {}]", x, y, z, delegate.getCenterChunkX(), delegate.getCenterChunkZ());
    } else {
      LOGGER.debug("Detected world access at coordinates out of bounds: ({}, {}, {}) accessed for region [{}, {}]", x, y, z, delegate.getCenterChunkX(), delegate.getCenterChunkZ());
    }
    return Optional.empty();
  }
  
  private void warnOutOfRegion(int x, int y, int z) {
    if (warn.getAndSet(false)) {
      LOGGER.warn("Detected world access at coordinates out of bounds: ({}, {}, {}) accessed for region [{}, {}]", x, y, z, delegate.getCenterChunkX(), delegate.getCenterChunkZ());
    } else {
      LOGGER.debug("Detected world access at coordinates out of bounds: ({}, {}, {}) accessed for region [{}, {}]", x, y, z, delegate.getCenterChunkX(), delegate.getCenterChunkZ());
    }
  }

  private void access(int x, int y, int z, Runnable action) {
    if (delegate.isInRegion(x, y, z)) {
      action.run();
    } else if (warn.getAndSet(false)) {
      LOGGER.warn("Detected world access at coordinates out of bounds: ({}, {}, {}) accessed for region [{}, {}]", x, y, z, delegate.getCenterChunkX(), delegate.getCenterChunkZ());
    } else {
      LOGGER.debug("Detected world access at coordinates out of bounds: ({}, {}, {}) accessed for region [{}, {}]", x, y, z, delegate.getCenterChunkX(), delegate.getCenterChunkZ());
    }
  }
}
