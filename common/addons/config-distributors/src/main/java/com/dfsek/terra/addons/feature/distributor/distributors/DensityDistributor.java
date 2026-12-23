package com.dfsek.terra.addons.feature.distributor.distributors;

import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.structure.feature.Distributor;
import com.dfsek.terra.api.util.MathUtil;


/**
 * (9) Natural patches: one candidate point per grid cell, jittered inside the cell with a margin (so points never
 * touch, like Poisson-disk sampling), and each candidate is kept with a probability read from a noise. Low noise
 * gives clearings, high noise gives dense groves, and the transition between them is gradual.
 * <p>
 * Probability = (noise - min) / (max - min), clamped to [0, 1].
 */
public class DensityDistributor implements Distributor {
    private final int cell;
    private final int jitter;
    private final NoiseSampler density;
    private final double min;
    private final double range;
    private final int salt;
    
    public DensityDistributor(int spacing, int margin, NoiseSampler density, double min, double max, int salt) {
        this.cell = Math.max(1, spacing);
        this.jitter = Math.max(1, cell - Math.max(0, margin));
        this.density = density;
        this.min = min;
        this.range = max - min;
        this.salt = salt;
    }
    
    @Override
    public boolean matches(int x, int z, long seed) {
        int cellX = Math.floorDiv(x, cell);
        int cellZ = Math.floorDiv(z, cell);
        long hash = MathUtil.murmur64(MathUtil.squash(cellX, cellZ) ^ seed ^ salt);
        int pointX = cellX * cell + (int) ((hash & Long.MAX_VALUE) % jitter);
        int pointZ = cellZ * cell + (int) (((hash >>> 32) & Long.MAX_VALUE) % jitter);
        if(x != pointX || z != pointZ) return false;
        
        double probability = range == 0 ? 1 : (density.noise(seed, x, z) - min) / range;
        if(probability <= 0) return false;
        if(probability >= 1) return true;
        double roll = (MathUtil.murmur64(hash ^ 0x9E3779B97F4A7C15L) >>> 11) * 0x1.0p-53; // uniform [0, 1)
        return roll < probability;
    }
}
