/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.config;

import ca.solostudios.strata.version.*;
import com.dfsek.paralithic.eval.parser.Parser.ParseOptions;
import com.dfsek.terra.api.addon.BaseAddon;
import com.dfsek.terra.api.properties.PropertyHolder;
import com.dfsek.terra.api.registry.key.*;
import com.dfsek.terra.api.registry.meta.*;
import com.dfsek.terra.api.tectonic.*;
import com.dfsek.terra.api.util.reflection.TypeKey;
import com.dfsek.terra.api.util.vector.Vector3;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.api.world.chunk.generation.stage.GenerationStage;
import com.dfsek.terra.api.world.chunk.generation.util.provider.ChunkGeneratorProvider;

import java.util.*;


public interface ConfigPack extends LoaderRegistrar, ConfigLoadingDelegate, CheckedRegistryHolder, RegistryProvider, Keyed<ConfigPack>, PropertyHolder {
    
    ConfigPack registerConfigType(ConfigType<?, ?> type, RegistryKey id, int priority);
    
    Map<BaseAddon, VersionRange> addons();
    
    BiomeProvider getBiomeProvider();
    
    List<GenerationStage> getStages();
    
    Loader getLoader();
    
    String getAuthor();
    
    Version getVersion();
    
    ParseOptions getExpressionParseOptions();
    
    <T> ConfigPack registerShortcut(TypeKey<T> clazz, String shortcut, ShortcutLoader<T> loader);
    
    default <T> ConfigPack registerShortcut(Class<T> clazz, String shortcut, ShortcutLoader<T> loader) {
        return registerShortcut(TypeKey.of(clazz), shortcut, loader);
    }
    
    ChunkGeneratorProvider getGeneratorProvider();
    
    /**
     * Whether or not this config pack biome's name is minimized.
     *
     * @return true if the biome's name is minimized, false otherwise
     */
    boolean isNamesMinimized();
    
    /**
     * Whether or not this config pack should generate vanilla structures.
     *
     * @return true if vanilla structures should be generated, false otherwise
     */
    boolean vanillaStructures();
    
    /**
     * Whether or not this config pack should generate vanilla caves.
     *
     * @return true if vanilla caves should be generated, false otherwise
     */
    boolean vanillaCaves();
    
    /**
     * Whether or not this config pack should generate vanilla mobs.
     *
     * @return true if vanilla mobs should be generated, false otherwise
     */
    boolean vanillaMobs();
    
    /**
     * Whether or not this config pack should generate vanilla decorations.
     *
     * @return true if vanilla decorations should be generated, false otherwise
     */
    boolean vanillaDecorations();
    
    /**
     * Whether or not this config pack should generate vanilla random spawn.
     *
     * @return true if vanilla random spawn should be generated, false otherwise
     */
    boolean vanillaRandomSpawn();
    
    /**
     * Whether or not this config pack should generate vanilla structure mob spawn.
     *
     * @return true if vanilla structure mob spawn should be generated, false otherwise
     */
    boolean vanillaStructureMobSpawn();
    
    /**
     * The spawn point of the world.
     *
     * @return the spawn point of the world
     */
    Vector3 getSpawnPoint();
}
