/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.bukkit.feature.config;

import com.dfsek.terra.api.properties.Properties;
import com.dfsek.terra.api.structure.feature.Feature;
import com.dfsek.terra.bukkit.feature.FeatureGenerationStage;
import org.jetbrains.annotations.NotNull;

import java.util.*;

/**
 * Represents a collection of features associated with different generation stages in a biome.
 * This class provides various utility methods to manage and query features.
 */
public record BiomeFeatures(Map<String, List<Feature>> features) implements Properties, Iterable<Map.Entry<String, List<Feature>>> {
  
  /**
   * Gets all features across all generation stages as a single list.
   *
   * @return A list containing all features from all stages
   */
  public Collection<List<Feature>> getAllFeatures() {
    return features.values();
  }
  
  /**
   * Gets all generation stages that have at least one feature.
   *
   * @return A set of all generation stages that have features
   */
  public Set<String> getStages() {
    return features.keySet();
  }
  
  /**
   * Gets all features as a flattened list.
   *
   * @return A list of all features across all stages
   */
  public List<Feature> flatten() {
    return features.values().stream()
      .flatMap(Collection::stream)
      .toList();
  }
  
  /**
   * Gets all features for the specified generation stage.
   *
   * @param stage The generation stage to get features for
   * @return A list of features for the specified stage, or an empty list if no features exist for the stage
   */
  public List<Feature> getFeatures(String stage) {
    return features.getOrDefault(stage, List.of());
  }
  
  /**
   * Checks if the specified generation stage has any features.
   *
   * @param stage The generation stage to check
   * @return true if the stage has at least one feature, false otherwise
   */
  public boolean hasFeatures(String stage) {
    return !getFeatures(stage).isEmpty();
  }
  
  /**
   * Gets an unmodifiable list of features for the specified generation stage.
   *
   * @param stage The generation stage to get features for
   * @return An unmodifiable list of features, or an empty list if no features exist for the stage
   */
  public @NotNull List<Feature> getFeatures(FeatureGenerationStage stage) {
    return getFeatures(stage.getID());
  }
  
  /**
   * Checks if the specified generation stage has any features.
   *
   * @param stage The generation stage to check
   * @return true if the stage has at least one feature, false otherwise
   */
  public boolean hasFeatures(FeatureGenerationStage stage) {
    return !getFeatures(stage).isEmpty();
  }
  
  @Override
  public @NotNull Iterator<Map.Entry<String, List<Feature>>> iterator() {
    return features.entrySet().iterator();
  }
}
