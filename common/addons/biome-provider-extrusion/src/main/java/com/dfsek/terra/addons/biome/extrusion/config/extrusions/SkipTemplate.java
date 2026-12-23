package com.dfsek.terra.addons.biome.extrusion.config.extrusions;

import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Value;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;

import com.dfsek.terra.addons.biome.extrusion.extrusions.ReplaceExtrusion.Skip;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;


public class SkipTemplate implements ObjectTemplate<Skip> {
    @Value("sampler")
    private @Meta NoiseSampler sampler;

    /** Above this the stage changes nothing. */
    @Value("above")
    private @Meta double above;

    /** The most the sampler changes from one height to the next. */
    @Value("change")
    private @Meta double change;

    /** Below it are balls, such as the distance to the nearest point, each with one biome in all of it. */
    @Value("uniform")
    @Default
    private @Meta boolean uniform = false;

    @Override
    public Skip get() {
        return new Skip(sampler, above, change, uniform);
    }
}
