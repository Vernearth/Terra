package com.dfsek.terra.addons.biome.pipeline.v2.source;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.Map;

import com.dfsek.terra.addons.biome.pipeline.v2.api.Source;
import com.dfsek.terra.addons.biome.pipeline.v2.api.biome.PipelineBiome;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.landscape.BiomeSection;


/** The biomes the {@code biome} section of the world file of the pack decides. */
public class WorldSource implements Source {
    private final BiomeSection section;
    private final Map<Biome, PipelineBiome> biomes = new Reference2ObjectOpenHashMap<>();

    public WorldSource(BiomeSection section) {
        this.section = section;
        section.possible().forEach(biome -> biomes.put(biome, PipelineBiome.from(biome)));
    }

    @Override
    public PipelineBiome get(long seed, int x, int z) {
        return biomes.get(section.at(seed, x, z));
    }

    @Override
    public Iterable<PipelineBiome> getBiomes() {
        return biomes.values();
    }
}
