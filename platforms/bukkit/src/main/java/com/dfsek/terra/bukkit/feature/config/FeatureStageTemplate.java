package com.dfsek.terra.bukkit.feature.config;

import com.dfsek.tectonic.api.config.template.ValidatedConfigTemplate;
import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.tectonic.api.exception.ValidationException;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.properties.PropertyKey;
import com.dfsek.terra.api.world.chunk.generation.stage.GenerationStage;
import com.dfsek.terra.bukkit.feature.FeatureGenerationStage;


public class FeatureStageTemplate implements ObjectTemplate<GenerationStage>, ValidatedConfigTemplate {
    private final Platform platform;
    private final PropertyKey<BiomeFeatures> biomeFeaturesKey;
    @Value("id")
    private String id;

    @Value("resolution")
    @Default
    private int resolution = 4;

    @Value("blend.sampler")
    @Default
    private NoiseSampler blendSampler = NoiseSampler.zero();

    @Value("blend.amplitude")
    @Default
    private double blendAmplitude = 0.0d;

    /** Whether its features go into the tunnels of the pack too. Without it they only stand under the sky and in the other caves. */
    @Value("tunnels")
    @Default
    private boolean tunnels = false;

    public FeatureStageTemplate(Platform platform, PropertyKey<BiomeFeatures> biomeFeaturesKey) {
        this.platform = platform;
        this.biomeFeaturesKey = biomeFeaturesKey;
    }


    @Override
    public FeatureGenerationStage get() {
        return new FeatureGenerationStage(platform, id, resolution, biomeFeaturesKey, blendSampler, blendAmplitude, tunnels);
    }

    @Override
    public boolean validate() throws ValidationException {
        if(!(resolution == 1
             || resolution == 2
             || resolution == 4
             || resolution == 8
             || resolution == 16)) throw new ValidationException(
            "Resolution must be power of 2 less than or equal to 16 (1, 2, 4, 8, 16), got: " + resolution);
        return true;
    }
}
