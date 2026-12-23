package com.dfsek.terra.addons.biome.extrusion.config.extrusions;

import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Value;

import com.dfsek.terra.addons.biome.extrusion.api.Extrusion;
import com.dfsek.terra.addons.biome.extrusion.api.ReplaceableBiome;
import com.dfsek.terra.addons.biome.extrusion.extrusions.ReplaceExtrusion;
import com.dfsek.terra.addons.biome.extrusion.extrusions.ReplaceExtrusion.Skip;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.util.collection.ProbabilityCollection;


public class ReplaceExtrusionTemplate extends SamplerExtrusionTemplate {
    @Value("to")
    private @Meta ProbabilityCollection<@Meta ReplaceableBiome> biomes;

    @Value("from")
    private @Meta String fromTag;

    /** Where this stage surely changes nothing, found with less work than its own sampler. */
    @Value("skip")
    @Default
    private @Meta Skip skip = null;

    @Override
    public Extrusion get() {
        return new ReplaceExtrusion(sampler, range, biomes, fromTag, skip);
    }
}
