package com.dfsek.terra.api.noise;

import com.dfsek.terra.api.properties.Properties;


/**
 * What shapes the ground of a biome, for tools that look at it. In the context of every biome with noise terrain.
 *
 * @param base      above 0 is ground
 * @param elevation added to it, without y
 * @param carving   above 0 is taken away
 */
public record TerrainSamplers(NoiseSampler base, NoiseSampler elevation, NoiseSampler carving) implements Properties {
}
