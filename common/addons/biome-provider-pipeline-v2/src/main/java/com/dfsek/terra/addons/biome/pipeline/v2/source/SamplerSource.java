package com.dfsek.terra.addons.biome.pipeline.v2.source;

import com.dfsek.terra.addons.biome.pipeline.v2.stable.StableWeights;
import com.dfsek.terra.addons.biome.pipeline.v2.stable.Weighted;
import com.dfsek.terra.addons.biome.pipeline.v2.api.Source;
import com.dfsek.terra.addons.biome.pipeline.v2.api.biome.PipelineBiome;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.collection.ProbabilityCollection;


public class SamplerSource implements Source, Weighted {
    private ProbabilityCollection<PipelineBiome> biomes;
    private final NoiseSampler sampler;
    private final boolean keepPlaces;

    public SamplerSource(ProbabilityCollection<PipelineBiome> biomes, NoiseSampler sampler, boolean keepPlaces) {
        this.keepPlaces = keepPlaces;
        this.biomes = biomes;
        this.sampler = sampler;
    }

    @Override
    public PipelineBiome get(long seed, int x, int z) {
        return biomes.get(sampler, x, z, seed);
    }

    @Override
    public Iterable<PipelineBiome> getBiomes() {
        return biomes.getContents();
    }
    
    @Override
    public void keepPlaces(StableWeights places) {
        if(keepPlaces) biomes = places.keep("source", sampler, biomes);
    }
}
