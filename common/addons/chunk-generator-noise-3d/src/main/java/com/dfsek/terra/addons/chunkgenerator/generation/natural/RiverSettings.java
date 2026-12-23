package com.dfsek.terra.addons.chunkgenerator.generation.natural;

import org.jetbrains.annotations.Nullable;

import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * (10) Rivers. A river runs where {@code |path(x, z)|} is close to 0, so any smooth 2D noise draws long winding lines
 * (the zero-crossings). Around the channel the terrain is pulled down into a valley, and the channel is filled with
 * water up to the water level.
 *
 * @param path           2D sampler whose zero-crossings are the rivers (e.g. low frequency OPEN_SIMPLEX_2)
 * @param width          channel half-width, in units of {@code |path|}
 * @param valleyWidth    extra half-width of the valley around the channel, in units of {@code |path|}
 * @param depth          depth of the channel below the water level at its centre, in blocks
 * @param valleySlope    density removed per block above the water level in the valley centre; higher = deeper valleys
 * @param waterLevel     water surface height
 * @param waterLevelWarp optional 2D sampler that moves the water level (rivers that step down through hills); null = flat
 * @param waterLevelWarpAmplitude blocks per unit of {@code waterLevelWarp}
 * @param meander        optional 2D sampler that displaces the path lookups, for more irregular bends; null = none
 * @param meanderAmplitude blocks per unit of {@code meander}
 */
public record RiverSettings(NoiseSampler path, double width, double valleyWidth, double depth, double valleySlope,
                            int waterLevel, @Nullable NoiseSampler waterLevelWarp, double waterLevelWarpAmplitude,
                            @Nullable NoiseSampler meander, double meanderAmplitude) {

    /** Distance-like value: 0 in the river centre, grows away from it. */
    public double pathValue(long seed, int x, int z) {
        double px = x, pz = z;
        if(meander != null) {
            px += meander.noise(seed + 101, x, z) * meanderAmplitude;
            pz += meander.noise(seed + 202, x, z) * meanderAmplitude;
        }
        return Math.abs(path.noise(seed, px, pz));
    }

    public int waterLevelAt(long seed, int x, int z) {
        if(waterLevelWarp == null) return waterLevel;
        return waterLevel + (int) Math.floor(waterLevelWarp.noise(seed + 303, x, z) * waterLevelWarpAmplitude);
    }

    /** 1 in the channel centre, 0 at the channel edge and outside. Smoothstepped. */
    public double channel(double pathValue) {
        return NaturalMath.smoothstep(1 - pathValue / width);
    }

    /** 1 in the channel, falling to 0 at the outer valley edge. Smoothstepped. */
    public double valley(double pathValue) {
        return NaturalMath.smoothstep(1 - pathValue / (width + valleyWidth));
    }
}
