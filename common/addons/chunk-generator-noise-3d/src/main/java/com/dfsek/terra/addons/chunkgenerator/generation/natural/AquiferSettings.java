package com.dfsek.terra.addons.chunkgenerator.generation.natural;

import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * (7) Local water tables: underground air below the local water level is flooded, so caves fill up to a level that
 * changes from region to region instead of being dry or flooded only at sea level.
 *
 * @param baseLevel      water table height where {@code level} outputs 0
 * @param level          2D sampler, the water table moves by {@code levelAmplitude} blocks per unit of output
 * @param levelAmplitude blocks per unit of {@code level}
 * @param presence       3D sampler; a cave is flooded only where it is above {@code threshold} (wet and dry cave systems)
 * @param threshold      see {@code presence}
 * @param minCover       solid blocks that must exist above a position (in this column) for it to count as underground
 */
public record AquiferSettings(int baseLevel, NoiseSampler level, double levelAmplitude, NoiseSampler presence,
                              double threshold, int minCover) {
    public int levelAt(long seed, int x, int z) {
        return baseLevel + (int) Math.floor(level.noise(seed, x, z) * levelAmplitude);
    }
}
