/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.bukkit.feature;

import com.dfsek.terra.api.world.landscape.Sites;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.bukkit.structure.BetterStructure;
import com.dfsek.terra.bukkit.structure.SiteStage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.structure.feature.Feature;
import com.dfsek.terra.api.properties.PropertyKey;
import com.dfsek.terra.api.util.Rotation;
import com.dfsek.terra.api.world.WritableWorld;
import com.dfsek.terra.api.world.chunk.generation.ProtoWorld;
import com.dfsek.terra.api.world.chunk.generation.util.Column;
import com.dfsek.terra.api.world.landscape.Landscape;
import com.dfsek.terra.api.world.landscape.PlantSection;
import com.dfsek.terra.api.world.landscape.PlantStage;
import com.dfsek.terra.api.world.landscape.Relief;
import com.dfsek.terra.bukkit.feature.config.BiomeFeatures;

import java.util.*;
import java.util.function.BiConsumer;


public class FeatureGenerationStage implements PlantStage {
  private final Platform platform;
  
  private final String id;
  
  private final String profile;
  
  private final int resolution;
  private final PropertyKey<BiomeFeatures> biomeFeaturesKey;
  private final NoiseSampler blendSampler;
  private final boolean doBlending;
  private final double blendAmplitude;
  private final boolean tunnels;
  
  public FeatureGenerationStage(Platform platform, String id, int resolution, PropertyKey<BiomeFeatures> biomeFeaturesKey,
                                NoiseSampler blendSampler, double blendAmplitude, boolean tunnels) {
    this.platform = platform;
    this.id = id;
    this.profile = "feature_stage:" + id;
    this.resolution = resolution;
    this.biomeFeaturesKey = biomeFeaturesKey;
    this.blendSampler = blendSampler;
    this.doBlending = blendAmplitude != 0.0d;
    this.blendAmplitude = blendAmplitude;
    this.tunnels = tunnels;
  }
  
  @Override
  @SuppressWarnings("try")
  public void populate(ProtoWorld world) {
    platform.getProfiler().push(profile);
    int cx = world.centerChunkX() << 4;
    int cz = world.centerChunkZ() << 4;
    long seed = world.getSeed();
    var context = world.getPack().getContext();
    Landscape landscape = context.has(Landscape.class) ? context.get(Landscape.class) : null;
    // What the world file of the pack plants, on the ground of the surface. Without one, or below it, every biome plants its own.
    PlantSection section = landscape == null || landscape.relief() == null ? null : landscape.plants(id);
    // Nothing grows into what stands on the sites of the world file
    boolean built = landscape != null && !landscape.builders().isEmpty() && isNear(landscape, world, cx, cz);
    Relief relief = tunnels || landscape == null ? null : landscape.relief();
    int[] surfaces = section == null ? null : landscape.relief().surfaces(seed, world.centerChunkX(), world.centerChunkZ());
    for (int chunkX = 0; chunkX < 16; chunkX += resolution) {
      for (int chunkZ = 0; chunkZ < 16; chunkZ += resolution) {
        int tx = cx + chunkX;
        int tz = cz + chunkZ;
        int finalChunkX = chunkX;
        int finalChunkZ = chunkZ;
        world.getBiomeProvider()
          .getColumn(
            tx + (doBlending ? (int) (blendSampler.noise(seed, tx, tz) * blendAmplitude) : 0),
            tz + (doBlending ? (int) (blendSampler.noise(seed + 1, tx, tz) * blendAmplitude) : 0),
            world)
          .forRanges(resolution, (min, max, biome) -> {
            for (int subChunkX = 0; subChunkX < resolution; subChunkX++) {
              for (int subChunkZ = 0; subChunkZ < resolution; subChunkZ++) {
                int x = subChunkX + tx;
                int z = subChunkZ + tz;
                long coordinateSeed = (seed * 31 + x) * 31 + z;
                Column<WritableWorld> column = world.column(x, z);
                List<Feature> own = biome.getContext().get(biomeFeaturesKey).features().getOrDefault(id, Collections.emptyList());
                BiConsumer<Feature, Boolean> plant = (feature, anyway) -> {
                  platform.getProfiler().push(feature.getID());
                  if (anyway || feature.getDistributor().matches(world, x, z, seed)) {
                    feature.getLocator()
                      .getSuitableCoordinates(column.clamp(min, max))
                      .forEach(y -> {
                        if (relief != null && relief.isTunnel(seed, x, y, z)) return;
                        if (built && landscape.isBuilt(world, x, y, z, reach(feature))) return;
                        var random = new Random(coordinateSeed * 31 + y);
                        feature.getStructure(world, x, y, z).generate(x, y, z, world, random, Rotation.NONE, finalChunkX, finalChunkZ);
                      });
                  }
                  platform.getProfiler().pop(feature.getID());
                };
                int surface = section == null ? 0 : surfaces[(x & 15) << 4 | z & 15];
                if (section == null || surface < min || surface >= max) {
                  own.forEach(feature -> plant.accept(feature, false));
                  continue;
                }
                for (Feature feature : section.at(seed, world, x, z, surface, biome)) {
                  if (feature == PlantSection.OF_THE_BIOME) own.forEach(each -> plant.accept(each, false));
                  else plant.accept(feature, true);
                }
              }
            }
          });
      }
    }
    platform.getProfiler().pop(profile);
  }
  
  /** Whether there is anything on a site in this chunk or right next to it: mostly not, and then no plant has to ask. */
  private static boolean isNear(Landscape landscape, ProtoWorld world, int x, int z) {
    for (Sites.Builder builder : landscape.builders()) {
      if (builder instanceof SiteStage stage && !stage.around(world, x - 12, z - 12, x + 27, z + 27).isEmpty()) return true;
    }
    return false;
  }
  
  private final Map<Feature, Integer> reaches = new ConcurrentHashMap<>();
  
  /** How far a feature goes from where it stands. */
  private int reach(Feature feature) {
    return reaches.computeIfAbsent(feature, each -> {
      int most = 1;
      for (Structure structure : each.getStructures().keySet()) {
        most = Math.max(most, structure instanceof BetterStructure known ? Math.min(12, Math.max(known.getModel().getWidth(), known.getModel().getLength()) / 2) : 2);
      }
      return most;
    });
  }
  
  @Override
  public String getID() {
    return id;
  }
}
