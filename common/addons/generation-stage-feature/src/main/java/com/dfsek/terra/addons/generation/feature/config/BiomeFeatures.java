/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.generation.feature.config;

import com.dfsek.terra.addons.generation.feature.FeatureGenerationStage;
import com.dfsek.terra.api.properties.Properties;
import com.dfsek.terra.api.structure.feature.Feature;
import org.jetbrains.annotations.*;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.*;

/**
 * Represents a collection of features associated with different generation stages in a biome.
 * This class provides various utility methods to manage and query features.
 */
public record BiomeFeatures(Map<FeatureGenerationStage, List<Feature>> features) implements Properties, Iterable<Map.Entry<FeatureGenerationStage, List<Feature>>> {
  
  /**
   * Gets an unmodifiable list of features for the specified generation stage.
   *
   * @param stage The generation stage to get features for
   * @return An unmodifiable list of features, or an empty list if no features exist for the stage
   */
  public @NotNull List<Feature> getFeatures(FeatureGenerationStage stage) {
    return features.getOrDefault(stage, List.of());
  }
  
  /**
   * Adds a feature to the specified generation stage.
   * If the stage doesn't exist in the features map, it will be created.
   *
   * @param stage   The generation stage to add the feature to
   * @param feature The feature to add
   * @return A new BiomeFeatures instance with the feature added
   */
  public BiomeFeatures withFeature(FeatureGenerationStage stage, Feature feature) {
    Map<FeatureGenerationStage, List<Feature>> newFeatures = new Object2ObjectOpenHashMap<>(features);
    newFeatures.computeIfAbsent(stage, k -> new ObjectArrayList<>()).add(feature);
    return new BiomeFeatures(newFeatures);
  }
  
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
  public Set<FeatureGenerationStage> getStages() {
    return features.keySet();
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
  public Collection<Feature> getFeatures(String stage) {
    for (var entry : features.entrySet()) {
      if (entry.getKey().getID().equalsIgnoreCase(stage)) {
        return entry.getValue();
      }
    }
    return List.of();
  }
  
  
  @Override
  public @NotNull Iterator<Map.Entry<FeatureGenerationStage, List<Feature>>> iterator() {
    return features.entrySet().iterator();
  }
}
