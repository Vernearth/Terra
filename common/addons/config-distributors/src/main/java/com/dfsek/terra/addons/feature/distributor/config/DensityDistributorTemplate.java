package com.dfsek.terra.addons.feature.distributor.config;

import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Value;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;

import com.dfsek.terra.addons.feature.distributor.distributors.DensityDistributor;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.structure.feature.Distributor;


/**
 * type: DENSITY
 * spacing: 6        # one candidate per 6x6 cell
 * margin: 2         # candidates stay 2 blocks from the cell edge, so they never touch
 * sampler: ...      # density noise
 * min: -0.2         # noise at or below this: no trees (clearing)
 * max: 0.6          # noise at or above this: every candidate (grove)
 * salt: 1234
 */
public class DensityDistributorTemplate implements ObjectTemplate<Distributor> {
    @Value("spacing")
    private @Meta int spacing;
    
    @Value("margin")
    @Default
    private @Meta int margin = 1;
    
    @Value("sampler")
    private @Meta NoiseSampler sampler;
    
    @Value("min")
    @Default
    private @Meta double min = -1;
    
    @Value("max")
    @Default
    private @Meta double max = 1;
    
    @Value("salt")
    @Default
    private @Meta int salt = 0;
    
    @Override
    public Distributor get() {
        return new DensityDistributor(spacing, margin, sampler, min, max, salt);
    }
}
