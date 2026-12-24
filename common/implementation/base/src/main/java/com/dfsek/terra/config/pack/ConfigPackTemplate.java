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

package com.dfsek.terra.config.pack;

import ca.solostudios.strata.version.Version;
import com.dfsek.tectonic.api.config.template.ConfigTemplate;
import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.util.vector.Vector3;
import com.dfsek.terra.api.world.chunk.generation.stage.GenerationStage;
import com.dfsek.terra.api.world.chunk.generation.util.provider.ChunkGeneratorProvider;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.*;


@SuppressWarnings({"unused", "FieldMayBeFinal"})
public class ConfigPackTemplate implements ConfigTemplate {
  @Value("id")
  private String id;
  
  @Value("variables")
  @Default
  private @Meta Map<String, @Meta Double> variables = new Object2ObjectOpenHashMap<>();
  
  @Value("beta.carving")
  @Default
  private @Meta boolean betaCarvers = false;
  
  @Value("structures.locatable")
  @Default
  private @Meta Map<@Meta String, @Meta String> locatable = new Object2ObjectOpenHashMap<>();
  
  @Value("blend.terrain.elevation")
  @Default
  private @Meta int elevationBlend = 4;
  
  @Value("vanilla.mobs")
  @Default
  private @Meta boolean vanillaMobs = true;
  
  @Value("vanilla.random-spawn")
  @Default
  private @Meta boolean vanillaRandomSpawn = true;
  
  @Value("vanilla.allow-structure-mob-spawn")
  @Default
  private @Meta boolean vanillaStructureMobSpawn = true;
  
  @Value("vanilla.caves")
  @Default
  private @Meta boolean vanillaCaves = false;
  
  @Value("vanilla.decorations")
  @Default
  private @Meta boolean vanillaDecorations = true;
  
  @Value("vanilla.structures")
  @Default
  private @Meta boolean vanillaStructures = true;
  
  @Value("author")
  @Default
  private String author = "Anon Y. Mous";
  
  @Value("disable.sapling")
  @Default
  private @Meta boolean disableSaplings = false;
  
  @Value("stages")
  @Default
  private @Meta List<@Meta GenerationStage> stages = Collections.emptyList();
  
  @Value("version")
  private Version version;
  
  @Value("disable.carvers")
  @Default
  private @Meta boolean disableCarvers = false;
  
  @Value("disable.structures")
  @Default
  private @Meta boolean disableStructures = false;
  
  @Value("disable.ores")
  @Default
  private @Meta boolean disableOres = false;
  
  @Value("disable.trees")
  @Default
  private @Meta boolean disableTrees = false;
  
  @Value("disable.flora")
  @Default
  private @Meta boolean disableFlora = false;
  
  @Value("generator")
  private @Meta ChunkGeneratorProvider generatorProvider;
  
  @Value("cache.biome.enable")
  @Default
  private boolean biomeCache = false;
  
  @Value("names-minimized")
  @Default
  private boolean isNamesMinized = false;
  
  @Value("spawn-point")
  @Default
  private Vector3 spawnPoint = null;
  
  public boolean disableCarvers() {
    return disableCarvers;
  }
  
  public boolean disableFlora() {
    return disableFlora;
  }
  
  public boolean disableOres() {
    return disableOres;
  }
  
  public boolean disableStructures() {
    return disableStructures;
  }
  
  public boolean disableTrees() {
    return disableTrees;
  }
  
  public boolean vanillaMobs() {
    return vanillaMobs;
  }
  
  public boolean vanillaCaves() {
    return vanillaCaves;
  }
  
  public boolean vanillaDecorations() {
    return vanillaDecorations;
  }
  
  public boolean vanillaStructures() {
    return vanillaStructures;
  }
  
  public boolean doBetaCarvers() {
    return betaCarvers;
  }
  
  public ChunkGeneratorProvider getGeneratorProvider() {
    return generatorProvider;
  }
  
  public List<GenerationStage> getStages() {
    return stages;
  }
  
  public Version getVersion() {
    return version;
  }
  
  public boolean isDisableSaplings() {
    return disableSaplings;
  }
  
  public String getID() {
    return id;
  }
  
  public String getAuthor() {
    return author;
  }
  
  public Map<String, Double> getVariables() {
    return variables;
  }
  
  public int getElevationBlend() {
    return elevationBlend;
  }
  
  public Map<String, String> getLocatable() {
    return locatable;
  }
  
  public boolean getBiomeCache() {
    return biomeCache;
  }
  
  public boolean isNamesMinized() {
    return isNamesMinized;
  }
  
  public Vector3 getSpawnPoint() {
    return spawnPoint;
  }
  
  public boolean vanillaRandomSpawn() {
    return vanillaRandomSpawn;
  }
  
  public boolean vanillaStructureMobSpawn() {
    return vanillaStructureMobSpawn;
  }
}
