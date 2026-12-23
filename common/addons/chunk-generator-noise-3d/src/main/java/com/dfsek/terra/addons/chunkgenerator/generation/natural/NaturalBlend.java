package com.dfsek.terra.addons.chunkgenerator.generation.natural;

import com.dfsek.terra.addons.chunkgenerator.config.noise.BiomeNoiseProperties;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.properties.PropertyKey;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;


/**
 * Biome terrain blending for (2) the gaussian kernel and (3) warped borders.
 * <p>
 * Vanilla Terra averages the base noise of every biome in a square of (2*distance+1)^2 neighbours with equal weight,
 * which makes transitions look boxy. Here neighbours are taken inside a circle and weighted by a gaussian of their
 * distance, and the positions where the neighbouring biomes are looked up can be displaced by a warp noise so the
 * blended borders do not follow the axes.
 */
public final class NaturalBlend {
    private static final int MEMO = 8;

    private NaturalBlend() {
    }

    public static double blend(BiomeProvider provider, NaturalSettings natural, PropertyKey<BiomeNoiseProperties> key,
                               int x, int y, int z, long seed, int step, int distance) {
        boolean gaussian = natural.gaussianBlend();
        NoiseSampler warp = natural.blendWarp();
        double warpAmplitude = natural.blendWarpAmplitude();
        double sigma = Math.max(distance, 1) * 0.5;
        double inv2Sigma2 = 1 / (2 * sigma * sigma);
        int radius2 = distance * distance + distance; // slightly round circle, keeps the 4 axis-aligned ends

        BiomeNoiseProperties[] seen = new BiomeNoiseProperties[MEMO];
        double[] samples = new double[MEMO];
        int count = 0;

        double runningNoise = 0;
        double runningDiv = 0;
        for(int xi = -distance; xi <= distance; xi++) {
            for(int zi = -distance; zi <= distance; zi++) {
                int d2 = xi * xi + zi * zi;
                if(gaussian && d2 > radius2) continue;
                int bx = x + xi * step;
                int bz = z + zi * step;
                if(warp != null) {
                    int ox = (int) Math.round(warp.noise(seed + 7919, bx, bz) * warpAmplitude);
                    int oz = (int) Math.round(warp.noise(seed + 7927, bx, bz) * warpAmplitude);
                    bx += ox;
                    bz += oz;
                }
                BiomeNoiseProperties properties = provider.getBiome(bx, y, bz, seed).getContext().get(key);

                // All neighbours sample at the cell centre, so the noise only depends on the properties instance.
                double sample = Double.NaN;
                for(int i = 0; i < count; i++) {
                    if(seen[i] == properties) {
                        sample = samples[i];
                        break;
                    }
                }
                if(Double.isNaN(sample)) {
                    sample = properties.base().noise(seed, x, y, z);
                    if(count < MEMO) {
                        seen[count] = properties;
                        samples[count++] = sample;
                    }
                }

                double weight = properties.blendWeight();
                if(gaussian) weight *= Math.exp(-d2 * inv2Sigma2);
                runningNoise += sample * weight;
                runningDiv += weight;
            }
        }
        return runningNoise / runningDiv;
    }
}
