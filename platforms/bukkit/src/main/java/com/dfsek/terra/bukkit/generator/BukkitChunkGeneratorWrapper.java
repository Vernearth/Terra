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

package com.dfsek.terra.bukkit.generator;

import com.dfsek.terra.api.world.chunk.generation.util.TerrainBlend;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.chunk.generation.ChunkGenerator;
import com.dfsek.terra.api.world.chunk.generation.util.GeneratorWrapper;
import com.dfsek.terra.api.world.info.WorldProperties;
import com.dfsek.terra.bukkit.world.BukkitWorldProperties;
import org.bukkit.*;
import org.bukkit.generator.*;
import org.jetbrains.annotations.*;
import org.slf4j.*;

import java.util.*;


public class BukkitChunkGeneratorWrapper extends org.bukkit.generator.ChunkGenerator implements GeneratorWrapper {
  private static final Logger LOGGER = LoggerFactory.getLogger(BukkitChunkGeneratorWrapper.class);
  private final BlockState air;
  private BukkitBlockPopulator blockPopulator;
  private ChunkGenerator delegate;
  private ConfigPack pack;
  
  
  public BukkitChunkGeneratorWrapper(ChunkGenerator delegate, ConfigPack pack, BlockState air) {
    this.delegate = delegate;
    this.pack = pack;
    this.air = air;
    this.blockPopulator = new BukkitBlockPopulator(pack, air);
  }
  
  /** How the chunks about to generate join the older ones. The game asks for the terrain in another step, maybe in another thread. */
  private final Map<Long, Job> jobs = new ConcurrentHashMap<>();
  
  private record Job(ConfigPack pack, ChunkGenerator generator, TerrainBlend blend) {
  }
  
  private static long key(int x, int z) {
    return (long) x << 32 | z & 0xFFFFFFFFL;
  }
  
  /** The pack is part of it: a reload between the two steps must not change it. */
  public void prepare(int x, int z, ConfigPack pack, ChunkGenerator generator, TerrainBlend blend) {
    jobs.put(key(x, z), new Job(pack, generator, blend));
  }
  
  public void setDelegate(ChunkGenerator delegate) {
    this.delegate = delegate;
  }
  
  @Override
  public @Nullable BiomeProvider getDefaultBiomeProvider(@NotNull WorldInfo worldInfo) {
    return new BukkitBiomeProvider(pack.getBiomeProvider());
  }
  
  @Override
  public void generateNoise(@NotNull WorldInfo worldInfo, @NotNull Random random, int x, int z, @NotNull ChunkData chunkData) {
    Job job = jobs.remove(key(x, z));
    if (job == null) job = new Job(pack, delegate, null);
    var profiler = org.bukkit.plugin.java.JavaPlugin.getPlugin(com.dfsek.terra.bukkit.TerraBukkitPlugin.class).getPlatform().getProfiler();
    long start = profiler.chunkStart();
    BukkitProtoChunk chunk = new BukkitProtoChunk(chunkData);
    job.generator.generateChunkData(chunk, new BukkitWorldProperties(worldInfo), job.pack.getBiomeProvider(), x, z, job.blend);
    chunk.finish();
    profiler.chunkEnd(start, true, job.pack, x, z, worldInfo.getSeed());
  }
  
  @Override
  public @NotNull List<BlockPopulator> getDefaultPopulators(@NotNull World world) {
    return List.of(blockPopulator);
  }
  
  @Override
  public @Nullable Location getFixedSpawnLocation(@NotNull World world, @NotNull Random random) {
    var point = pack.getSpawnPoint();
    return point == null ? null : new Location(world, point.getX(), point.getY(), point.getZ());
  }
  
  @Override
  public boolean shouldGenerateCaves() {
    return pack.vanillaCaves();
  }
  
  @Override
  public boolean shouldGenerateDecorations() {
    return pack.vanillaDecorations();
  }
  
  @Override
  public boolean shouldGenerateMobs() {
    return pack.vanillaMobs();
  }
  
  @Override
  public boolean shouldGenerateStructures() {
    return pack.vanillaStructures();
  }
  
  public ConfigPack getPack() {
    return pack;
  }
  
  public void setPack(ConfigPack pack, World world) {
    world.getPopulators().clear();
    this.pack = pack;
    this.blockPopulator = new BukkitBlockPopulator(pack, air);
    delegate = pack.getGeneratorProvider().newInstance(pack);
    world.getPopulators().add(blockPopulator);
  }
  
  @Override
  public ChunkGenerator getHandle() {
    return delegate;
  }
  
  private record SeededVector(int x, int z, WorldProperties worldProperties) {
    @Override
    public boolean equals(Object obj) {
      if (obj instanceof SeededVector that) {
        return this.z == that.z && this.x == that.x && this.worldProperties.equals(that.worldProperties);
      }
      return false;
    }
    
    @Override
    public int hashCode() {
      int code = x;
      code = 31 * code + z;
      return 31 * code + worldProperties.hashCode();
    }
  }
}
