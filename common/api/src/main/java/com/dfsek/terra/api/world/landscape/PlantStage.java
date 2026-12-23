/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.world.landscape;

import com.dfsek.terra.api.registry.key.StringIdentifiable;
import com.dfsek.terra.api.world.chunk.generation.stage.GenerationStage;


/** A stage that plants the features of the biomes, and can take them from a {@link PlantSection}. */
public interface PlantStage extends GenerationStage, StringIdentifiable {
}
