package com.dfsek.terra.addons.chunkgenerator.generation.natural;

import org.jetbrains.annotations.Nullable;

import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * Optional "natural terrain" features of the NOISE_3D generator. Every feature is OFF by default, and with all of them
 * off the generator runs exactly the same code as before (bit-identical worlds).
 *
 * @param smoothInterpolation (1) smoothstep weights in the 4x4x4 density interpolation, removes terracing on slopes
 * @param gaussianBlend       (2) circular gaussian kernel for biome terrain blending instead of a square average
 * @param blendWarp           (3) 2D sampler that displaces the biome lookups used for blending, so borders follow no grid
 * @param blendWarpAmplitude  (3) displacement in blocks for a sampler output of 1
 * @param paletteDepth        (5) 2D sampler that varies the thickness of the surface palette (dirt/sand layers)
 * @param paletteDepthAmount  (5) how strongly it varies; 0.5 means from 0.5x to 1.5x
 * @param erosion             (6) 2D sampler (e.g. PSEUDO_EROSION) subtracted from the density
 * @param erosionStrength     (6) density removed for an erosion output of 1
 * @param aquifers            (7) local water tables, see {@link AquiferSettings}; null = off
 * @param carverEdge          (8) 3D sampler that roughens cave walls; null = off
 * @param carverEdgeWidth     (8) width of the rough band in carver units
 * @param rivers              (10) rivers, see {@link RiverSettings}; null = off
 * @param riverLevels         stepped rivers inside river biomes, see {@link RiverLevels}; null = off
 * @param paletteBlend        (11) blocks over which the surfaces of two biomes mix at their border; 0 = a straight cut
 * @param waters              height of the water of each column, see {@link Waters}; null = off
 * @param waterLayers         whether it goes down an eighth of a block at a time
 * @param tunnels             ways through the rock, see {@link Tunnels}; null = off
 * @param storeys             caves one over the other, see {@link Storeys}; null = off
 */
public record NaturalSettings(boolean smoothInterpolation,
                              boolean gaussianBlend,
                              @Nullable NoiseSampler blendWarp,
                              double blendWarpAmplitude,
                              @Nullable NoiseSampler paletteDepth,
                              double paletteDepthAmount,
                              @Nullable NoiseSampler erosion,
                              double erosionStrength,
                              @Nullable AquiferSettings aquifers,
                              @Nullable NoiseSampler carverEdge,
                              double carverEdgeWidth,
                              @Nullable RiverSettings rivers,
                              @Nullable RiverLevels riverLevels,
                              int paletteBlend,
                              @Nullable NoiseSampler waters,
                              boolean waterLayers,
                              @Nullable Tunnels tunnels,
                              @Nullable Storeys storeys) {
    public static final NaturalSettings OFF = new NaturalSettings(false, false, null, 0, null, 0, null, 0, null, null, 0, null, null, 0, null, false, null, null);

    /** True when the density interpolation (ChunkInterpolator) must use the natural code path. */
    public boolean customDensity() {
        return smoothInterpolation || gaussianBlend || blendWarp != null;
    }

    /** True when anything at all differs from the vanilla Terra generator. */
    public boolean any() {
        return customDensity() || paletteDepth != null || erosion != null || aquifers != null || carverEdge != null ||
               rivers != null || riverLevels != null || paletteBlend > 0 || waters != null || tunnels != null || storeys != null;
    }
}
