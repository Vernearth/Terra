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

package com.dfsek.terra.bukkit;

import com.dfsek.tectonic.api.TypeRegistry;
import com.dfsek.tectonic.api.depth.DepthTracker;
import com.dfsek.tectonic.api.exception.LoadException;
import com.dfsek.terra.AbstractPlatform;
import com.dfsek.terra.api.addon.BaseAddon;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.event.events.platform.PlatformReloadEvent;
import com.dfsek.terra.api.handle.*;
import com.dfsek.terra.api.world.biome.PlatformBiome;
import com.dfsek.terra.bukkit.events.*;
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper;
import com.dfsek.terra.bukkit.handles.*;
import com.dfsek.terra.bukkit.nms.Initializer;
import com.dfsek.terra.bukkit.world.BukkitPlatformBiome;
import org.bukkit.Bukkit;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.NotNull;
import org.slf4j.*;

import java.io.File;
import java.util.*;


public class PlatformImpl extends AbstractPlatform {
  private static final Logger LOGGER = LoggerFactory.getLogger(PlatformImpl.class);
  
  private final ItemHandle itemHandle = new BukkitItemHandle();
  
  private final WorldHandle handle = new BukkitWorldHandle();
  
  private final TerraBukkitPlugin plugin;
  
  private int generationThreads;
  
  /** The one of Terra, which also feeds the Dream Profiler when the server has it. */
  private final com.dfsek.terra.bukkit.profiler.GenerationProfiler profiler = new com.dfsek.terra.bukkit.profiler.GenerationProfiler(super.getProfiler());
  
  public PlatformImpl(TerraBukkitPlugin plugin) {
    generationThreads = getGenerationThreadsWithReflection("ca.spottedleaf.moonrise.common.util.MoonriseCommon", "WORKER_THREADS", "Moonrise");
    if (generationThreads == 0) {
      generationThreads = 1;
    }
    this.plugin = plugin;
    com.dfsek.terra.config.diagnostic.PackDiagnoser.setBlocks(() -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet().stream()
      .map(net.minecraft.resources.Identifier::getPath).toList());
    load();
  }
  
  public TerraBukkitPlugin getPlugin() {
    return plugin;
  }
  
  @Override
  public @NotNull com.dfsek.terra.bukkit.profiler.GenerationProfiler getProfiler() {
    return profiler;
  }
  
  @Override
  public boolean reload() {
    getTerraConfig().load(this);
    getRawConfigRegistry().clear();
    com.dfsek.terra.bukkit.events.LingerTracker.clear();
    boolean succeed = getRawConfigRegistry().loadAll(this);
    
    getEventManager().callEvent(new PlatformReloadEvent(this, false));
    
    // Binds the reloaded biomes to the NMS registry.
    com.dfsek.terra.bukkit.nms.dimension.TerraDimensions.export(getConfigRegistry());
    com.dfsek.terra.config.diagnostic.PackReports.flush();
    com.dfsek.terra.bukkit.mythic.MythicSpawns.rebuild(getConfigRegistry());
    
    Bukkit.getWorlds().forEach(world -> {
      if (world.getGenerator() instanceof BukkitChunkGeneratorWrapper wrapper) {
        getConfigRegistry().get(wrapper.getPack().getRegistryKey()).ifPresent(pack -> {
          wrapper.setPack(pack, world);
          if (((org.bukkit.craftbukkit.CraftWorld) world).getHandle().getChunkSource().getGenerator() instanceof com.dfsek.terra.bukkit.nms.NMSChunkGeneratorDelegate generator) {
            generator.setPack(pack);
          }
          if (BiomeEventRegistry.register(pack)) {
            LOGGER.info("Registered biome events for world {}", world);
            BiomeEventScheduler.getAcceptedWorlds().add(world);
          }
          LOGGER.info("Replaced pack in chunk generator for world {}", world);
        });
      }
    });
    
    getEventManager().callEvent(new PlatformReloadEvent(this, true));
    
    
    return succeed;
  }
  
  @Override
  public @NotNull String platformName() {
    return "Bukkit";
  }
  
  @Override
  public void runPossiblyUnsafeTask(@NotNull Runnable runnable) {
    plugin.getGlobalRegionScheduler().run(plugin, task -> runnable.run());
  }
  
  @Override
  public void runAfter(int delay, Runnable task) {
    plugin.getGlobalRegionScheduler().runDelayed(plugin, $ -> task.run(), delay);
  }
  
  @Override
  public void runRepeated(int delay, int period, Runnable task) {
    plugin.getGlobalRegionScheduler().runAtFixedRate(plugin, $ -> task.run(), delay, period);
  }
  
  @Override
  protected Iterable<BaseAddon> platformAddon() {
    return List.of(Initializer.nmsAddon(this));
  }
  
  @Override
  public @NotNull WorldHandle getWorldHandle() {
    return handle;
  }
  
  @Override
  public @NotNull File getDataFolder() {
    return plugin.getDataFolder();
  }
  
  @Override
  public @NotNull ItemHandle getItemHandle() {
    return itemHandle;
  }
  
  @Override
  public int getGenerationThreads() {
    return generationThreads;
  }
  
  @Override
  public void register(TypeRegistry registry) {
    super.register(registry);
    registry.registerLoader(BlockState.class, (type, o, loader, depthTracker) -> handle.createBlockState((String) o))
      .registerLoader(PlatformBiome.class, (type, o, loader, depthTracker) -> parseBiome((String) o, depthTracker))
      .registerLoader(EntityType.class, (type, o, loader, depthTracker) -> EntityType.valueOf((String) o));
    
  }
  
  @Override
  public void log(String message) {
    Bukkit.getConsoleSender().sendRichMessage("<green>[Terra] <white>" + message);
  }
  
  @Override
  public ClassLoader getClassLoaderForAddons() {
    return plugin.getClassLoaderForAddons();
  }
  
  private BukkitPlatformBiome parseBiome(String id, DepthTracker depthTracker) throws LoadException {
    if (!id.startsWith("minecraft:")) throw new LoadException("Invalid biome identifier " + id, depthTracker);
    return new BukkitPlatformBiome(org.bukkit.block.Biome.valueOf(id.toUpperCase(Locale.ROOT).substring(10)));
  }
}
