package com.dfsek.terra.addons.chunkgenerator.generation.math.samplers;

import com.dfsek.terra.api.world.chunk.generation.util.TerrainBlend;


/** The terrain of a chunk, moved to meet the older chunks around it. */
public class BlendedSampler extends Sampler3D {
    private final TerrainBlend blend;
    private final int minY, maxY;
    
    public BlendedSampler(Sampler3D terrain, TerrainBlend blend, int minY, int maxY) {
        super(terrain);
        this.blend = blend;
        this.minY = minY;
        this.maxY = maxY;
    }
    
    @Override
    public double sample(double x, double y, double z) {
        return super.sample(x, source(x, y, z), z);
    }
    
    @Override
    public double sample(int x, int y, int z) {
        if (!blend.isMoved(x, z)) return super.sample(x, y, z);
        return super.sample((double) x, source(x, y, z), z);
    }
    
    private double source(double x, double y, double z) {
        return Math.clamp(blend.source((int) Math.round(x), y, (int) Math.round(z)), minY, maxY - 1);
    }

    /** What it is joined to can be higher. */
    @Override
    public int top(int x, int z) {
        return Integer.MAX_VALUE;
    }
}
